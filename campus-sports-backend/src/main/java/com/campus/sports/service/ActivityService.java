package com.campus.sports.service;

import com.campus.sports.dto.ActivityRequest;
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

    public ActivityService(ActivityMapper activities) {
        this.activities = activities;
    }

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
        if (!Set.of("published", "mine", "joined").contains(scope)) {
            throw new ResponseStatusException(BAD_REQUEST, "未知的活动列表");
        }
        if (viewer == null && !"published".equals(scope)) {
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
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void register(MemberVO user, long id, boolean join) {
        if (!user.student()) throw new ResponseStatusException(FORBIDDEN, "仅学生可报名");
        // 报名和取消共用活动行锁，避免最后一个名额被重复分配。
        Activity activity = activities.lockPublished(id);
        if (activity == null) throw new ResponseStatusException(NOT_FOUND, "活动未发布");
        if (!activity.startTime.isAfter(now())) throw new ResponseStatusException(CONFLICT, "活动已开始，报名已截止");
        if (!join) {
            activities.leave(id, user.id());
            return;
        }
        if (activities.joined(id, user.id())) return;
        if (activities.participants(id) >= activity.capacity) throw new ResponseStatusException(CONFLICT, "报名人数已满");
        activities.join(id, user.id());
    }
}
