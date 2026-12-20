package com.campus.sports.service;

import com.campus.sports.mapper.AdminOrderMapper;
import com.campus.sports.mapper.VenueSettingsMapper;
import com.campus.sports.mapper.AdminOrderMapper.Query;
import com.campus.sports.vo.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(readOnly = true)
public class AdminOrderService {
    private static final Map<String, Set<String>> STATES = Map.of(
            "orders", Set.of("VALID", "PENDING_PAYMENT", "CONFIRMED", "CANCELLED", "EXPIRED", "COMPLETED", "NO_SHOW", "ARCHIVED",
                    "CHECKIN_DUE", "CHECKIN_LATE", "CHECKED_IN", "IN_USE", "VERIFY"),
            "payments", Set.of("RECEIVED", "PENDING", "SUCCESS", "FAILED", "CLOSED", "REFUNDING", "REFUNDED"),
            "refunds", Set.of("OVERDUE", "RETURNED", "PENDING", "FAILED", "SUCCESS"));
    private final AdminOrderMapper data;
    private final RoleService roles;
    private final VenueSettingsMapper venues;
    private final boolean demo;

    public AdminOrderService(AdminOrderMapper data, RoleService roles, VenueSettingsMapper venues, Environment environment) {
        this.data = data;
        this.venues = venues;
        this.roles = roles;
        this.demo = environment.matchesProfiles("demo");
    }

    private Long manager(MemberVO actor) {
        return actor.manager() ? actor.id() : null;
    }

    public List<VenueOptionVO> venues(MemberVO actor) {
        roles.require(actor, "ORDER_VIEW");
        roles.require(actor, "VENUE_VIEW");
        return data.venues(manager(actor));
    }

    public PageVO<AdminOrder> list(MemberVO actor, String view, String keyword, String status, Long venueId,
                                   LocalDate from, LocalDate to, int page, int size) {
        boolean finance = roles.require(actor, "ORDER_VIEW").contains("FINANCE_VIEW");
        if (!finance && !"orders".equals(view)) throw new ResponseStatusException(FORBIDDEN, "缺少财务权限");
        if (!STATES.containsKey(view) || (!status.isEmpty() && !STATES.get(view).contains(status))
                || keyword.length() > 128 || page < 1 || size < 1 || size > 100
                || (from != null && (from.getYear() < 1000 || from.getYear() > 9999))
                || (to != null && (to.getYear() < 1000 || to.getYear() > 9999 || from != null && to.isBefore(from)))) {
            throw new ResponseStatusException(BAD_REQUEST, "请核对日期、查询条件和页码");
        }
        if (venueId != null) {
            roles.require(actor, "VENUE_VIEW");
            if (actor.manager() && !venues.assigned(actor.id(), venueId)) {
                throw new ResponseStatusException(FORBIDDEN, "场地不在管理范围内");
            }
        }
        var time = now();
        var query = new Query(manager(actor), finance, view, keyword.strip(), status, venueId, from,
                to == null || to.equals(LocalDate.of(9999, 12, 31)) ? null : to.plusDays(1),
                time, time.minusMinutes(RefundService.ALERT_MINUTES), (page - 1L) * size, size, null);
        long total = data.count(query);
        return new PageVO<>(query.offset() >= total ? List.of() : data.list(query), total, page, size);
    }

    public AdminOrder.Detail detail(MemberVO actor, String no) {
        var permissions = roles.require(actor, "ORDER_VIEW");
        boolean finance = permissions.contains("FINANCE_VIEW");
        var time = now();
        var query = new Query(manager(actor), finance, "orders", "", "", null, null, null, time, null, 0, 1, no);
        // 先在同一只读事务内匹配负责场地，未授权订单与不存在的订单返回相同结果。
        var order = data.list(query).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "未找到预约订单"));
        boolean admin = actor.admin() && finance;
        boolean cancel = admin && order.checkinTime() == null && time.isBefore(order.startTime()) && ("CONFIRMED".equals(order.status())
                || ("PENDING_PAYMENT".equals(order.status()) && time.isBefore(order.expireTime())));
        boolean retry = admin && ("FAILED".equals(order.refundStatus()) || "PENDING".equals(order.refundStatus()));
        return new AdminOrder.Detail(order, finance ? data.attempts(no) : null, data.events(no, finance),
                cancel, retry, admin && demo, permissions.contains("ORDER_CHECKIN"));
    }
}
