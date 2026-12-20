package com.campus.sports.mapper;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AttendanceMapper {
    record Checkin(LocalDateTime checkinTime, String operator, String checkinMethod, Integer distanceMeters) {}

    @Select("""
            SELECT c.checkin_time, u.username AS operator, c.checkin_method, c.distance_meters FROM reservation_checkin c
            JOIN sys_user u ON u.id=c.operator_id WHERE c.reservation_id=#{id}
            """)
    Checkin checkin(long id);

    @Insert("""
            INSERT INTO reservation_checkin(reservation_id, checkin_time, operator_id, checkin_method, distance_meters)
            VALUES (#{id}, #{time}, #{actor}, #{method}, #{distance})
            """)
    void register(long id, LocalDateTime time, long actor, String method, Integer distance);

    @Select("""
            SELECT r.id FROM reservation r JOIN reservation_checkin c ON c.reservation_id=r.id
            WHERE r.status='CONFIRMED' AND r.end_time<=#{time}
            ORDER BY r.end_time,r.id LIMIT 100 FOR UPDATE OF r SKIP LOCKED
            """)
    List<Long> lockFinished(LocalDateTime time);

    @Update("UPDATE reservation SET status=#{status} WHERE id=#{id} AND status='CONFIRMED'")
    int finish(long id, String status);

    @Select("SELECT EXISTS(SELECT 1 FROM reservation_review WHERE reservation_id=#{id})")
    boolean reviewed(long id);

    @Insert("""
            INSERT INTO reservation_review(reservation_id, user_id, rating, content, visibility, created_at)
            VALUES (#{id}, #{user}, #{rating}, #{content}, #{visibility}, NOW())
            """)
    void review(long id, long user, int rating, String content, String visibility);

    @Update("UPDATE reservation SET status=#{result} WHERE id=#{id} AND status=#{expected}")
    int correct(long id, String expected, String result);

    @Insert("""
            INSERT INTO reservation_event(reservation_id, actor_id, action, reason, finance_only)
            VALUES (#{id},#{actor},#{action},#{reason},FALSE)
            """)
    void correction(long id, long actor, String action, String reason);

    record Area(Double latitude, Double longitude, Integer radius) {}

    @Select("""
            SELECT checkin_latitude AS latitude, checkin_longitude AS longitude, checkin_radius AS radius
            FROM venue WHERE id=#{id}
            """)
    Area area(long id);

    @Update("""
            UPDATE venue SET checkin_latitude=#{area.latitude}, checkin_longitude=#{area.longitude},
                             checkin_radius=#{area.radius}, checkin_revision=checkin_revision+1 WHERE id=#{id}
            """)
    void setArea(long id, Area area);

    @Select("""
            SELECT latitude, longitude, radius FROM venue_checkin_history
            WHERE venue_id=#{id} AND revision=#{revision}
            """)
    Area snapshot(long id, int revision);

    @Select("SELECT checkin_revision FROM venue WHERE id=#{id} FOR UPDATE")
    Integer lockRevision(long id);

    @Select("SELECT status='OPEN' FROM venue WHERE id=#{id}")
    boolean open(long id);

    @Select("""
            SELECT COUNT(*) FROM reservation WHERE venue_id=#{id} AND end_time>#{now}
              AND (status='CONFIRMED' OR (status='PENDING_PAYMENT' AND expire_time>#{now}))
            """)
    int active(long id, LocalDateTime now);

    @Insert("""
            INSERT INTO venue_checkin_history(venue_id,revision,latitude,longitude,radius,operator_id)
            SELECT id,checkin_revision,checkin_latitude,checkin_longitude,checkin_radius,#{actor}
            FROM venue WHERE id=#{id}
            """)
    void recordArea(long id, long actor);

    @Update("""
            UPDATE reservation SET checkin_revision=#{revision}
            WHERE venue_id=#{id} AND checkin_revision IS NULL AND end_time>#{now}
              AND (status='CONFIRMED' OR (status='PENDING_PAYMENT' AND expire_time>#{now}))
            """)
    void bindInitialArea(long id, int revision, LocalDateTime now);

    record Change(int revision, Integer radius, String operator, LocalDateTime changedAt) {}

    @Select("""
            SELECT h.revision,h.radius,u.username AS operator,h.changed_at FROM venue_checkin_history h
            LEFT JOIN sys_user u ON u.id=h.operator_id WHERE h.venue_id=#{id}
            ORDER BY h.revision DESC LIMIT 10
            """)
    List<Change> changes(long id);
}
