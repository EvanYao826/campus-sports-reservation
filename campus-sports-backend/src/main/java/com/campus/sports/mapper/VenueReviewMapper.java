package com.campus.sports.mapper;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
public interface VenueReviewMapper {
    record Score(long venueId, BigDecimal average, long total) {}
    record Distribution(int rating, long total) {}
    record Comment(int rating, String content, LocalDate day) {}

    String VISIBLE = """
            FROM reservation_review rv JOIN reservation r ON r.id=rv.reservation_id
            WHERE r.status='COMPLETED' AND r.user_id=rv.user_id
            AND (rv.visibility='PUBLIC' OR (#{managed} AND rv.visibility='VENUE'))
            """;

    @Select("SELECT r.venue_id, ROUND(AVG(rv.rating),1) AS average, COUNT(*) AS total " + VISIBLE + """
            AND (#{manager} IS NULL OR EXISTS
                (SELECT 1 FROM venue_manager m WHERE m.venue_id=r.venue_id AND m.user_id=#{manager}))
            GROUP BY r.venue_id
            """)
    List<Score> scores(boolean managed, Long manager);

    @Select("SELECT rv.rating, COUNT(*) AS total " + VISIBLE + " AND r.venue_id=#{id} GROUP BY rv.rating ORDER BY rv.rating DESC")
    List<Distribution> distribution(long id, boolean managed);

    @Select("SELECT rv.rating, rv.content, DATE(rv.created_at) AS day " + VISIBLE + """
            AND r.venue_id=#{id} AND (#{rating}=0 OR rv.rating=#{rating})
            ORDER BY rv.id DESC LIMIT 10 OFFSET #{offset}
            """)
    List<Comment> comments(long id, boolean managed, int rating, long offset);
}
