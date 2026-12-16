package com.campus.sports.venue;

import com.campus.sports.user.Accounts.Member;
import java.math.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
public class VenueService {
    private final JdbcTemplate db;
    public VenueService(JdbcTemplate db) { this.db = db; }

    public static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.of("Asia/Shanghai")).withNano(0);
    }

    public record Venue(long id, String name, String location, String sport, String image, boolean indoor,
                        String description, String status, LocalTime opens, LocalTime closes,
                        BigDecimal price) {}

    public List<Venue> list(Member staff, LocalDate day) {
        boolean scoped = staff != null && staff.role().equals("VENUE_MANAGER");
        return db.query("""
            SELECT v.*, c.category_name,c.image,s.start_time,s.end_time,
              CASE WHEN v.pricing_type='FREE' THEN 0 ELSE
                (SELECT MIN(unit_price) FROM venue_price_rule p WHERE p.venue_id=v.id
                 AND p.effective_date<=? AND (p.end_date IS NULL OR p.end_date>=?)) END price
            FROM venue v JOIN venue_category c ON c.id=v.category_id
            JOIN venue_schedule s ON s.venue_id=v.id AND s.week_day=?
            WHERE (?=FALSE OR EXISTS (SELECT 1 FROM venue_manager m WHERE m.venue_id=v.id AND m.user_id=?))
            ORDER BY v.id
            """, (rs,n) -> new Venue(rs.getLong("id"),rs.getString("venue_name"),rs.getString("location"),
                rs.getString("category_name"),rs.getString("image"),rs.getBoolean("indoor"),rs.getString("description"),
                rs.getString("status"),rs.getObject("start_time",LocalTime.class),rs.getObject("end_time",LocalTime.class),
                rs.getBigDecimal("price")), day, day, day.getDayOfWeek().getValue(), scoped, scoped ? staff.id() : 0);
    }

    public record Slot(LocalDateTime start, LocalDateTime end, BigDecimal amount, String reason, List<BigDecimal> rates) {}
    private record Rate(LocalTime start, LocalTime end, BigDecimal price) {}
    private record Block(long venue, long user, LocalDateTime start, LocalDateTime end) {}

    public record Schedule(Venue venue, List<Slot> slots) {}

    public Schedule availability(long id, long user, LocalDate day, int minutes, LocalDateTime now) {
        if (day.isBefore(now.toLocalDate()) || day.isAfter(now.toLocalDate().plusDays(7))
                || !List.of(60,90,120).contains(minutes)) {
            throw new ResponseStatusException(BAD_REQUEST,"日期或时长超出预约范围");
        }
        Venue venue = list(null,day).stream().filter(v -> v.id==id).findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,"场地当天未开放"));
        List<Block> blocks = db.query("""
            SELECT venue_id,user_id,start_time,end_time FROM reservation
            WHERE (venue_id=? OR user_id=?) AND start_time<? AND end_time>?
              AND (status='CONFIRMED' OR (status='PENDING_PAYMENT' AND expire_time>?))
            UNION ALL
            SELECT venue_id,0,start_time,end_time FROM venue_maintenance
            WHERE venue_id=? AND status IN ('PLANNED','ACTIVE') AND start_time<? AND end_time>?
            """,(r,n)-> new Block(r.getLong(1),r.getLong(2),r.getObject(3,LocalDateTime.class),r.getObject(4,LocalDateTime.class)),
                id,user,day.plusDays(1),day,now,id,day.plusDays(1),day);
        List<Rate> rates = db.query("""
            SELECT start_time,end_time,unit_price FROM venue_price_rule
            WHERE venue_id=? AND effective_date<=? AND (end_date IS NULL OR end_date>=?)
            """,(r,n)-> new Rate(r.getObject(1,LocalTime.class),r.getObject(2,LocalTime.class),r.getBigDecimal(3)),id,day,day);
        var slots = new ArrayList<Slot>();
        var close = day.atTime(venue.closes);
        for (var start=day.atTime(venue.opens); !start.plusMinutes(minutes).isAfter(close); start=start.plusMinutes(30)) {
            var end = start.plusMinutes(minutes);
            String reason = !venue.status.equals("OPEN") ? "暂停预约" : !start.isAfter(now) ? "已过时" :
                    blocked(blocks,id,user,start,end);
            var prices = new ArrayList<BigDecimal>();
            for (var t=start; t.isBefore(end); t=t.plusMinutes(30)) {
                if (venue.price != null && venue.price.signum() == 0) {
                    prices.add(BigDecimal.ZERO);
                    continue;
                }
                LocalTime from=t.toLocalTime(), to=t.plusMinutes(30).toLocalTime();
                var match = rates.stream().filter(p -> !from.isBefore(p.start) && !to.isAfter(p.end)).toList();
                if (match.size()!=1) reason="未定价";
                else prices.add(match.get(0).price);
            }
            BigDecimal total=prices.stream().reduce(BigDecimal.ZERO,BigDecimal::add).divide(BigDecimal.valueOf(2),2,RoundingMode.HALF_UP);
            slots.add(new Slot(start,end,total,reason,prices));
        }
        return new Schedule(venue,slots);
    }

    private String blocked(List<Block> blocks,long venue,long user,LocalDateTime start,LocalDateTime end) {
        for (Block b: blocks) {
            if (b.start.isBefore(end) && b.end.isAfter(start)) {
                if (b.user==0) return "维护中";
                return b.user==user ? "已有预约" : "已约满";
            }
        }
        // Every existing booking lasts at least one hour. One adjacent booking per side
        // suffices to detect any chain exceeding the two-hour limit.
        long minutes=Duration.between(start,end).toMinutes();
        for (Block b:blocks) {
            if (b.user==user && user!=0 && b.venue==venue && (b.start.equals(end) || b.end.equals(start))) {
                minutes+=Duration.between(b.start,b.end).toMinutes();
            }
        }
        return minutes>120 ? "连续超时" : null;
    }
}
