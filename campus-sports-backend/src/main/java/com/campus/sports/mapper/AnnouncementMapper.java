package com.campus.sports.mapper;

import com.campus.sports.vo.Announcement;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AnnouncementMapper {
    String FIELDS = "id,category,title,cover,pinned,status,publish_time,expires_at,revision";
    String VISIBLE = """
            status='PUBLISHED' AND publish_time <= #{now}
            AND (expires_at IS NULL OR expires_at > #{now})
            """;

    @Select("SELECT " + FIELDS + ",NULL AS content FROM sys_notice WHERE " + VISIBLE
            + " ORDER BY pinned DESC,publish_time DESC,id DESC")
    List<Announcement> published(LocalDateTime now);

    @Select("SELECT " + FIELDS + ",content FROM sys_notice WHERE id=#{id} AND " + VISIBLE)
    Announcement detail(long id, LocalDateTime now);

    @Select("SELECT " + FIELDS + ",content FROM sys_notice ORDER BY id DESC")
    List<Announcement> manage();

    @Insert("""
            INSERT INTO sys_notice(category,title,content,cover,pinned,status,publish_time,expires_at,operator_id)
            VALUES (#{a.category},#{a.title},#{a.content},#{a.cover},#{a.pinned},#{a.status},
                    #{a.publishTime},#{a.expiresAt},#{operator})
            """)
    void create(Announcement a, long operator);

    @Update("""
            UPDATE sys_notice SET category=#{a.category},title=#{a.title},content=#{a.content},cover=#{a.cover},
                pinned=#{a.pinned},status=#{a.status},publish_time=#{a.publishTime},expires_at=#{a.expiresAt},
                operator_id=#{operator},revision=revision+1
            WHERE id=#{a.id} AND revision=#{a.revision}
            """)
    int edit(Announcement a, long operator);

    @Update("""
            UPDATE sys_notice SET status='WITHDRAWN',operator_id=#{operator},revision=revision+1
            WHERE id=#{id} AND revision=#{revision} AND status='PUBLISHED'
            """)
    int withdraw(long id, int revision, long operator);

    @Delete("DELETE FROM sys_notice WHERE id=#{id} AND revision=#{revision} AND status!='PUBLISHED'")
    int delete(long id, int revision);

    record Popular(long id, long total) {}

    @Select("""
            SELECT v.id, COUNT(*) AS total FROM reservation r JOIN venue v ON v.id=r.venue_id
            WHERE r.created_at >= DATE_SUB(#{now}, INTERVAL 7 DAY) AND r.created_at <= #{now}
              AND r.status IN ('CONFIRMED','COMPLETED') AND v.status='OPEN'
            GROUP BY v.id ORDER BY total DESC, v.id LIMIT 3
            """)
    List<Popular> popular(LocalDateTime now);
}
