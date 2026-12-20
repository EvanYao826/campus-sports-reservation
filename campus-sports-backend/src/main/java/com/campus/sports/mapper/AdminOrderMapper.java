package com.campus.sports.mapper;

import com.campus.sports.vo.AdminOrder;
import com.campus.sports.vo.VenueOptionVO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AdminOrderMapper {
    record Query(Long manager, boolean finance, String view, String keyword, String status, Long venueId,
                 LocalDate from, LocalDate until, LocalDateTime now, LocalDateTime refundCutoff,
                 long offset, int size, String no) {}

    long count(Query query);
    List<AdminOrder> list(Query query);

    @Select("""
            SELECT v.id, v.venue_name AS name FROM venue v
            WHERE (#{manager} IS NULL OR EXISTS
                (SELECT 1 FROM venue_manager m WHERE m.user_id=#{manager} AND m.venue_id=v.id))
            ORDER BY v.id
            """)
    List<VenueOptionVO> venues(Long manager);

    @Select("""
            SELECT p.payment_no, p.amount, p.status, p.created_at, p.paid_at, p.updated_at
            FROM payment_order p JOIN reservation r ON r.id=p.reservation_id
            WHERE r.reservation_no=#{no} ORDER BY p.id DESC
            """)
    List<AdminOrder.Attempt> attempts(String no);

    @Select("""
            SELECT e.action, u.username AS actor, e.reason, e.occurred_at
            FROM reservation_event e JOIN reservation r ON r.id=e.reservation_id
            LEFT JOIN sys_user u ON u.id=e.actor_id
            WHERE r.reservation_no=#{no} AND (#{finance} OR NOT e.finance_only) ORDER BY e.id DESC
            """)
    List<AdminOrder.Event> events(String no, boolean finance);
}
