package com.campus.sports.activity;

import com.campus.sports.user.Accounts.Member;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.venue.VenueService.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class ActivityService {
    private static final Set<String> SPORTS = Set.of("篮球", "羽毛球", "网球", "乒乓球", "跑步", "其他");
    private final JdbcTemplate db;
    private final SimpleJdbcInsert insert;

    public ActivityService(JdbcTemplate db) {
        this.db = db;
        insert = new SimpleJdbcInsert(db).withTableName("sport_activity")
                .usingGeneratedKeyColumns("id")
                .usingColumns("applicant_id", "title", "sport", "organizer", "leader",
                        "location", "start_time", "end_time", "capacity", "description");
    }

    public record Proposal(String title, String sport, String organizer, String location,
                           LocalDateTime startTime, LocalDateTime endTime, int capacity, String description) {}
    public record Review(String decision, String reason) {}
    public record Activity(long id, String title, String sport, String organizer, String leader, String location,
                           LocalDateTime startTime, LocalDateTime endTime, int capacity, String description,
                           String status, LocalDateTime createdAt, String applicantName, String reviewReason,
                           LocalDateTime reviewedAt, int count, boolean joined, boolean mine) {}

    private String required(String input, int limit, String field) {
        if (input == null || input.isBlank() || input.strip().length() > limit) {
            throw new ResponseStatusException(BAD_REQUEST, field + "不能为空，最多 " + limit + " 个字符");
        }
        return input.strip();
    }

    public long submit(Member user, Proposal proposal) {
        if (!user.student()) throw new ResponseStatusException(FORBIDDEN, "仅学生可申报活动");
        if (proposal.sport == null || !SPORTS.contains(proposal.sport))
            throw new ResponseStatusException(BAD_REQUEST, "请选择运动项目");
        if (proposal.startTime == null || proposal.endTime == null
                || !proposal.startTime.withNano(0).isAfter(now())
                || !proposal.endTime.withNano(0).isAfter(proposal.startTime.withNano(0))) {
            throw new ResponseStatusException(BAD_REQUEST, "活动须在未来开始，结束时间须晚于开始时间");
        }
        if (proposal.capacity < 1 || proposal.capacity > 1000)
            throw new ResponseStatusException(BAD_REQUEST, "活动人数须在 1 到 1000 人之间");

        return insert.executeAndReturnKey(new MapSqlParameterSource()
                .addValue("applicant_id", user.id())
                .addValue("title", required(proposal.title, 80, "活动名称"))
                .addValue("sport", proposal.sport)
                .addValue("organizer", required(proposal.organizer, 80, "举办单位"))
                .addValue("leader", user.username())
                .addValue("location", required(proposal.location, 120, "活动地点"))
                .addValue("start_time", proposal.startTime.withNano(0))
                .addValue("end_time", proposal.endTime.withNano(0))
                .addValue("capacity", proposal.capacity)
                .addValue("description", required(proposal.description, 2000, "活动介绍"))).longValue();
    }

    public enum Scope { PUBLISHED, MINE, JOINED, ADMIN, DETAIL }

    public List<Activity> list(Member user, Scope scope, Long id) {
        boolean admin = scope == Scope.ADMIN;
        if (user == null && scope != Scope.PUBLISHED && scope != Scope.DETAIL)
            throw new ResponseStatusException(UNAUTHORIZED, "请登录后查看个人活动");
        if (user != null && (admin ? !"ADMIN".equals(user.role()) : !user.student()))
            throw new ResponseStatusException(FORBIDDEN, "无权查看此活动列表");

        Long viewerId = user == null ? null : user.id();
        String condition = switch (scope) {
            case PUBLISHED -> "a.status='APPROVED'";
            case MINE -> "a.applicant_id = ?";
            case JOINED -> "a.status='APPROVED' AND signup.user_id IS NOT NULL";
            case ADMIN -> "TRUE";
            case DETAIL -> "a.id=? AND (a.status='APPROVED' OR a.applicant_id=?)";
        };
        String order = scope == Scope.PUBLISHED
                ? "a.end_time <= CURRENT_TIMESTAMP, a.start_time, a.id" : "a.id DESC";
        Object[] params = switch (scope) {
            case MINE -> new Object[]{viewerId, viewerId};
            case DETAIL -> new Object[]{viewerId, id, viewerId};
            default -> new Object[]{viewerId};
        };
        return db.query("""
                SELECT a.*, u.username, u.real_name, signup.user_id AS joined_id,
                   (SELECT COUNT(*) FROM activity_registration x WHERE x.activity_id=a.id) AS participants
                FROM sport_activity a JOIN sys_user u ON u.id=a.applicant_id
                LEFT JOIN activity_registration signup ON signup.activity_id=a.id AND signup.user_id=?
                WHERE
                """ + condition + " ORDER BY " + order, (r, n) -> {
            boolean mine = viewerId != null && r.getLong("applicant_id") == viewerId;
            return new Activity(r.getLong("id"), r.getString("title"), r.getString("sport"),
                    r.getString("organizer"), r.getString("username"), r.getString("location"),
                    r.getObject("start_time", LocalDateTime.class), r.getObject("end_time", LocalDateTime.class),
                    r.getInt("capacity"), r.getString("description"), r.getString("status"),
                    r.getObject("created_at", LocalDateTime.class), admin ? r.getString("real_name") : null,
                    mine || admin ? r.getString("review_reason") : null,
                    mine || admin ? r.getObject("reviewed_at", LocalDateTime.class) : null, r.getInt("participants"),
                    r.getObject("joined_id") != null, mine);
        }, params);
    }

    public void review(Member reviewer, long id, Review review) {
        if (!"ADMIN".equals(reviewer.role())) throw new ResponseStatusException(FORBIDDEN, "无审核权限");
        boolean approve = "APPROVED".equals(review.decision);
        if (!approve && !"REJECTED".equals(review.decision))
            throw new ResponseStatusException(BAD_REQUEST, "请选择通过或驳回");
        String reason = approve ? null : required(review.reason, 300, "驳回原因");
        int changed = db.update("""
                UPDATE sport_activity SET status=?, reviewer_id=?, reviewed_at=CURRENT_TIMESTAMP, review_reason=?
                WHERE id=? AND status='PENDING' AND (?='REJECTED' OR start_time>CURRENT_TIMESTAMP)
                """, review.decision, reviewer.id(), reason, id, review.decision);
        if (changed != 1) throw new ResponseStatusException(CONFLICT, "活动已处理或开始时间已过，请刷新后核对");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void register(Member user, long id, boolean join) {
        if (!user.student()) throw new ResponseStatusException(FORBIDDEN, "仅学生可报名");
        // 同一活动的报名和取消共用活动行锁，避免最后一个名额被重复分配。
        var activity = db.query("""
                SELECT start_time, capacity FROM sport_activity WHERE id=? AND status='APPROVED' FOR UPDATE
                """, (r, n) -> new Quota(r.getObject(1, LocalDateTime.class), r.getInt(2)), id)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "活动未发布"));
        if (!activity.start.isAfter(now())) throw new ResponseStatusException(CONFLICT, "活动已开始，报名已截止");
        if (!join) {
            db.update("DELETE FROM activity_registration WHERE activity_id=? AND user_id=?", id, user.id());
            return;
        }
        if (db.queryForObject("SELECT COUNT(*) FROM activity_registration WHERE activity_id=? AND user_id=?",
                Integer.class, id, user.id()) > 0) return;
        if (db.queryForObject("SELECT COUNT(*) FROM activity_registration WHERE activity_id=?", Integer.class, id)
                >= activity.capacity) throw new ResponseStatusException(CONFLICT, "报名人数已满");
        db.update("INSERT INTO activity_registration(activity_id,user_id) VALUES (?,?)", id, user.id());
    }

    private record Quota(LocalDateTime start, int capacity) {}
}
