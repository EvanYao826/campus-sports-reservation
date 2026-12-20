package com.campus.sports.service;

import com.campus.sports.dto.ActivityRequest;
import com.campus.sports.dto.ActivityChange;
import com.campus.sports.mapper.AccountMapper;
import com.campus.sports.mapper.ActivityMapper.Conflict;
import com.campus.sports.dto.ActivityReviewRequest;
import com.campus.sports.entity.Activity;
import com.campus.sports.mapper.ActivityMapper;
import com.campus.sports.vo.ActivityVO;
import com.campus.sports.vo.MemberVO;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
public class ActivityService {
    private static final Set<String> SPORTS = Set.of("篮球", "羽毛球", "网球", "乒乓球", "跑步", "其他");
    private final ActivityMapper activities;

    private final AccountMapper accounts;

    public ActivityService(ActivityMapper activities, AccountMapper accounts) {
        this.accounts = accounts;
        this.activities = activities;
    }

    @Transactional
    public long submit(MemberVO user, ActivityRequest input) {
        if (!user.student()) throw new ResponseStatusException(FORBIDDEN, "仅学生可申报活动");
        if (input.sport() == null || !SPORTS.contains(input.sport())) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择运动项目");
        }
        if (input.startTime() == null || input.endTime() == null || !input.startTime().withNano(0).isAfter(now())
                || !input.endTime().withNano(0).isAfter(input.startTime().withNano(0))) {
            throw new ResponseStatusException(BAD_REQUEST, "活动须在未来开始，结束时间须晚于开始时间");
        }
        if (input.capacity() < 1 || input.capacity() > 1000) {
            throw new ResponseStatusException(BAD_REQUEST, "活动人数须在 1 到 1000 人之间");
        }

        Activity activity = new Activity();
        activity.applicantId = user.id();
        activity.leader = user.username();
        activity.title = required(input.title(), 80, "活动名称");
        activity.sport = input.sport();
        activity.organizer = required(input.organizer(), 80, "举办单位");
        activity.location = required(input.location(), 120, "活动地点");
        activity.startTime = input.startTime().withNano(0);
        activity.endTime = input.endTime().withNano(0);
        activity.capacity = input.capacity();
        activity.description = required(input.description(), 2000, "活动介绍");
        requireActive(user);
        activities.insert(activity);
        return activity.id;
    }

    private String required(String input, int limit, String field) {
        if (input == null || input.isBlank() || input.strip().length() > limit) {
            throw new ResponseStatusException(BAD_REQUEST, field + "不能为空，最多 " + limit + " 个字符");
        }
        return input.strip();
    }

    public List<ActivityVO> list(MemberVO viewer, String scope) {
        if (!Set.of("published", "recent", "mine", "joined").contains(scope)) {
            throw new ResponseStatusException(BAD_REQUEST, "未知的活动列表");
        }
        if (viewer == null && !Set.of("published", "recent").contains(scope)) {
            throw new ResponseStatusException(UNAUTHORIZED, "请登录后查看个人活动");
        }
        return activities.list(viewerId(viewer), scope, null);
    }

    public ActivityVO detail(MemberVO viewer, long id) {
        return activities.list(viewerId(viewer), "DETAIL", id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "找不到该活动"));
    }

    private Long viewerId(MemberVO viewer) {
        if (viewer == null) return null;
        if (!viewer.student()) throw new ResponseStatusException(FORBIDDEN, "无权查看此活动列表");
        return viewer.id();
    }

    public List<ActivityVO> reviewList(MemberVO reviewer) {
        if (!reviewer.admin()) throw new ResponseStatusException(FORBIDDEN, "无审核权限");
        return activities.list(reviewer.id(), "ADMIN", null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void review(MemberVO reviewer, long id, ActivityReviewRequest review) {
        if (!reviewer.admin()) throw new ResponseStatusException(FORBIDDEN, "无审核权限");
        boolean approve = "APPROVED".equals(review.decision());
        if (!approve && !"REJECTED".equals(review.decision())) {
            throw new ResponseStatusException(BAD_REQUEST, "请选择通过或驳回");
        }
        String reason = approve ? null : required(review.reason(), 300, "驳回原因");
        if (activities.review(id, reviewer.id(), review.decision(), reason) != 1) {
            throw new ResponseStatusException(CONFLICT, "活动已处理或开始时间已过，请刷新后核对");
        }
        activities.notifyParticipants(id, "ACTIVITY_" + review.decision(), approve ? "活动已发布" : reason);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void change(MemberVO actor, long id, ActivityChange input) {
        if (!actor.admin()) throw new ResponseStatusException(FORBIDDEN, "无管理权限");
        var current = activities.lockPublished(id);
        if (current == null || !current.startTime.isAfter(now()) || input.revision() == null || input.revision() != current.revision) {
            throw new ResponseStatusException(CONFLICT, "活动已变更或已开始，请刷新后核对");
        }
        boolean cancel = "CANCEL".equals(input.action());
        if (!cancel && !"CHANGE".equals(input.action())) throw new ResponseStatusException(BAD_REQUEST, "请选择变更或取消");
        String reason = required(input.reason(), 300, "原因");
        var start = cancel ? current.startTime : input.startTime();
        var end = cancel ? current.endTime : input.endTime();
        if (start == null || end == null || !start.withNano(0).isAfter(now()) || !end.withNano(0).isAfter(start.withNano(0))) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对新的活动时间");
        }
        String location = cancel ? current.location : required(input.location(), 120, "活动地点");
        activities.change(id, cancel ? "CANCELLED" : "APPROVED",
                new ActivityChange(current.revision, input.action(), reason, location, start.withNano(0), end.withNano(0)));
        activities.notifyParticipants(id, cancel ? "ACTIVITY_CANCELLED" : "ACTIVITY_CHANGED", reason);
    }

    private void requireActive(MemberVO user) {
        if (accounts.lockActive(user.id()) == null) throw new ResponseStatusException(FORBIDDEN, "账号不可用");
    }

    public record Confirmation(int revision, List<Conflict> conflicts) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<Conflict> register(MemberVO user, long id, boolean join, Confirmation confirmation) {
        if (!user.student()) throw new ResponseStatusException(FORBIDDEN, "仅学生可报名");
        requireActive(user);
        // 报名和取消共用活动行锁，避免最后一个名额被重复分配。
        Activity activity = activities.lockPublished(id);
        if (activity == null) throw new ResponseStatusException(NOT_FOUND, "活动未发布");
        if (!activity.startTime.isAfter(now())) throw new ResponseStatusException(CONFLICT, "活动已开始，报名已截止");
        if (!join) {
            activities.leave(id, user.id());
            return List.of();
        }
        if (activities.joined(id, user.id())) return List.of();
        if (activity.revision != (confirmation == null ? 0 : confirmation.revision())) {
            throw new ResponseStatusException(CONFLICT, "活动安排已变化，请刷新后重新核对");
        }
        if (activities.participants(id) >= activity.capacity) throw new ResponseStatusException(CONFLICT, "报名人数已满");
        var conflicts = activities.conflicts(user.id(), activity.startTime, activity.endTime);
        if (!conflicts.isEmpty() && (confirmation == null || !conflicts.equals(confirmation.conflicts()))) return conflicts;
        activities.join(id, user.id());
        return List.of();
    }
}
