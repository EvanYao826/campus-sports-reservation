package com.campus.sports.mapper;

import com.campus.sports.vo.DashboardReport.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface DashboardReportMapper {
    record Range(Long manager, Long venueId, boolean viewVenues, LocalDate previous, LocalDate start, LocalDate until) {}

    // 所有预约、排行、流水和明细均在 SQL 中按场地授权过滤。
    String SCOPE = """
            (#{venueId} IS NULL OR r.venue_id=#{venueId}) AND (#{manager} IS NULL OR EXISTS (SELECT 1 FROM venue_manager m
                WHERE m.user_id = #{manager} AND m.venue_id = r.venue_id))
            """;
    String VALID = " r.status IN ('CONFIRMED','COMPLETED','NO_SHOW','ARCHIVED') ";

    @Select("""
            SELECT DATE(r.start_time) AS day, HOUR(r.start_time) AS start_hour, COUNT(*) AS total
            FROM reservation r WHERE r.start_time >= #{previous} AND r.start_time < #{until}
            AND """ + VALID + " AND " + SCOPE + " GROUP BY DATE(r.start_time), HOUR(r.start_time)")
    List<Bucket> bookings(Range range);

    @Select("""
            SELECT v.id, v.venue_name AS name, c.category_name AS sport, COALESCE(v.image,c.image) AS image,
                   COUNT(r.id) AS total
            FROM venue v JOIN venue_category c ON c.id=v.category_id
            LEFT JOIN reservation r ON r.venue_id=v.id AND r.start_time >= #{start} AND r.start_time < #{until}
            AND """ + VALID + """
            WHERE (#{venueId} IS NULL OR v.id=#{venueId}) AND (#{manager} IS NULL OR EXISTS (SELECT 1 FROM venue_manager m
                WHERE m.user_id = #{manager} AND m.venue_id = v.id))
            AND (#{viewVenues} OR r.id IS NOT NULL)
            GROUP BY v.id,c.id ORDER BY total DESC, v.id
            """)
    List<Court> courts(Range range);

    List<State> states(Long manager, Long venueId, LocalDate start, LocalDate until, java.time.LocalDateTime now);

    List<Recent> latest(Long manager, Long venueId, boolean finance, java.time.LocalDateTime now);

    @Select("""
            SELECT COALESCE(SUM(p.amount),0) FROM payment_order p
            JOIN reservation r ON r.id=p.reservation_id
            WHERE p.paid_at >= #{start} AND p.paid_at < #{until} AND
            """ + SCOPE)
    BigDecimal receipts(Range range);

    @Select("""
            SELECT COALESCE(SUM(f.amount),0) FROM refund_order f
            JOIN payment_order p ON p.id=f.payment_id JOIN reservation r ON r.id=p.reservation_id
            WHERE f.status='SUCCESS' AND f.refunded_at >= #{start} AND f.refunded_at < #{until} AND
            """ + SCOPE)
    BigDecimal refunds(Range range);

    @Select("""
            SELECT COUNT(*) FROM sys_user u JOIN sys_user_role ur ON ur.user_id=u.id
            JOIN sys_role s ON s.id=ur.role_id
            WHERE s.role_code='STUDENT' AND u.status='ACTIVE' AND u.created_at >= #{start} AND u.created_at < #{until}
            """)
    long newStudents(Range range);

    record Attendance(long todayTotal, long checkinDue, long inUse) {}
    Attendance attendance(Long manager, java.time.LocalDateTime now);
}
