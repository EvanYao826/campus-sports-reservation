package com.campus.sports.service;

import com.campus.sports.mapper.AdminUserMapper;
import com.campus.sports.mapper.DashboardMapper;
import com.campus.sports.mapper.DashboardReportMapper;
import com.campus.sports.vo.DashboardReport;
import com.campus.sports.vo.DashboardVO;
import com.campus.sports.vo.MemberVO;
import java.time.LocalDateTime;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.campus.sports.utils.CampusTime.now;

@Service
public class DashboardService {
    private final RoleService roles;
    private final DashboardMapper data;
    private final AdminUserMapper users;
    private final DashboardReportMapper reports;

    public DashboardService(RoleService roles, DashboardMapper data, AdminUserMapper users, DashboardReportMapper reports) {
        this.reports = reports;
        this.roles = roles;
        this.data = data;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public DashboardVO overview(MemberVO actor, Integer days) {
        if (days != null && !Set.of(1, 7, 30).contains(days)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "统计范围仅支持今天、近 7 天或近 30 天");
        }
        var permissions = roles.permissions(actor);
        Long manager = actor.manager() ? actor.id() : null;
        boolean venues = permissions.contains("VENUE_VIEW");
        boolean orders = permissions.contains("ORDER_VIEW");
        var time = now();
        boolean refundTasks = days != null && actor.admin() && orders && permissions.contains("FINANCE_VIEW");
        var attendance = orders && days != null ? reports.attendance(manager, time) : null;
        return new DashboardVO(permissions,
                venues ? data.venues(manager, false) : null,
                venues ? data.venues(manager, true) : null,
                orders ? data.orders(manager, null, null) : null,
                orders ? data.orders(manager, time.toLocalDate(), null) : null,
                attendance == null ? null : attendance.todayTotal(),
                attendance == null ? null : attendance.checkinDue(),
                attendance == null ? null : attendance.inUse(),
                orders ? data.orders(manager, null, time) : null,
                actor.admin() ? users.count("students", "", "ACTIVE") : null,
                actor.admin() ? users.count("staff", "", "ACTIVE") : null,
                actor.admin() ? data.pendingActivities() : null,
                days != null && orders && permissions.contains("ORDER_CHECKIN") ? data.pendingVerification(manager, time) : null,
                refundTasks ? data.failedRefunds() : null,
                refundTasks ? data.overdueRefunds(time.minusMinutes(RefundService.ALERT_MINUTES)) : null,
                time, days == null || !orders ? null : report(manager, time, days, venues, permissions.contains("FINANCE_VIEW")));
    }

    private DashboardReport report(Long manager, LocalDateTime time, int days, boolean venues, boolean finance) {
        var today = time.toLocalDate();
        var start = today.minusDays(days - 1);
        var range = new DashboardReportMapper.Range(manager, venues, start.minusDays(days), start, today.plusDays(1));
        DashboardReport.Finance amounts = null;
        if (finance) {
            // 分别汇总实际收款和退款，避免失败重试、跨日退款改变原日收款。
            var received = reports.receipts(range);
            var refunded = reports.refunds(range);
            amounts = new DashboardReport.Finance(received, refunded, received.subtract(refunded));
        }
        return new DashboardReport(start, today, reports.bookings(range), reports.courts(range),
                reports.latest(manager, finance, time), amounts, manager == null ? reports.newStudents(range) : null);
    }
}
