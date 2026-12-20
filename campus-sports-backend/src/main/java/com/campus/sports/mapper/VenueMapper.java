package com.campus.sports.mapper;

import com.campus.sports.entity.PriceRule;
import com.campus.sports.entity.TimeBlock;
import com.campus.sports.vo.VenueVO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface VenueMapper {
    @Select("SELECT id FROM venue WHERE id = #{id} FOR UPDATE")
    Long lock(long id);

    @Update("""
            UPDATE venue SET status = #{status} WHERE id = #{id}
              AND (#{manager} IS NULL OR EXISTS
                (SELECT 1 FROM venue_manager m WHERE m.user_id = #{manager} AND m.venue_id = #{id}))
            """)
    int changeStatus(@Param("id") long id, @Param("status") String status, @Param("manager") Long manager);

    List<VenueVO> list(@Param("day") LocalDate day, @Param("weekday") int weekday,
                         @Param("venue") Long venue, @Param("manager") Long manager);

    @Select("""
            SELECT venue_id, user_id, start_time, end_time FROM reservation
            WHERE (#{venue} IS NULL OR venue_id = #{venue} OR user_id = #{user}) AND start_time < #{until} AND end_time > #{day}
              AND (status = 'CONFIRMED' OR (status = 'PENDING_PAYMENT' AND expire_time > #{now}))
            UNION ALL
            SELECT venue_id, 0, start_time, end_time FROM venue_maintenance
            WHERE (#{venue} IS NULL OR venue_id = #{venue}) AND status IN ('PLANNED', 'ACTIVE') AND start_time < #{until} AND end_time > #{day}
            """)
    List<TimeBlock> blocks(@Param("venue") Long venue, @Param("user") long user, @Param("day") LocalDate day,
                           @Param("until") LocalDate until, @Param("now") LocalDateTime now);

    @Select("""
            SELECT venue_id, start_time, end_time, unit_price FROM venue_price_rule
            WHERE (#{venue} IS NULL OR venue_id = #{venue}) AND effective_date <= #{day} AND day_type IN ('ALL', IF(WEEKDAY(#{day}) < 5,'WEEKDAY','WEEKEND'))
                AND (end_date IS NULL OR end_date >= #{day})
            """)
    List<PriceRule> prices(@Param("venue") Long venue, @Param("day") LocalDate day);

    @Select("SELECT checkin_radius IS NOT NULL FROM venue WHERE id=#{id}")
    boolean hasArea(long id);

    @Select("""
            SELECT DISTINCT vm.venue_id FROM venue_manager vm
            JOIN sys_user u ON u.id=vm.user_id AND u.status='ACTIVE'
            JOIN sys_user_role ur ON ur.user_id=u.id
            JOIN sys_role r ON r.id=ur.role_id AND r.role_code='VENUE_MANAGER'
            JOIN sys_role_permission rp ON rp.role_id=r.id
            JOIN sys_permission p ON p.id=rp.permission_id AND p.permission_code='ORDER_CHECKIN'
            """)
    java.util.Set<Long> staffed();
}
