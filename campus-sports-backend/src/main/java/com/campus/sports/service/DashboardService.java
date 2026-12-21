package com.campus.sports.service;

import com.campus.sports.mapper.AdminUserMapper;
import com.campus.sports.mapper.DashboardMapper;
import com.campus.sports.mapper.DashboardReportMapper;
import com.campus.sports.vo.DashboardReport;
import com.campus.sports.vo.DashboardVO;
import com.campus.sports.vo.MemberVO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import com.campus.sports.mapper.VenueSettingsMapper;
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

    private final VenueSettingsMapper settings;

    public DashboardService(RoleService roles, DashboardMapper data, AdminUserMapper users, DashboardReportMapper reports,
                            VenueSettingsMapper settings) {
        this.settings = settings;
        this.reports = reports;
        this.roles = roles;
        this.data = data;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public DashboardVO overview(MemberVO actor, Integer days, LocalDate from, LocalDate to, Long venueId) {
        if (days != null && !Set.of(1, 7, 30).contains(days)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "统计范围仅支持今天、近 7 天或近 30 天");
        }
        if (from != null || to != null) {
            if (days != null || from == null || to == null || from.getYear() < 1001 || to.getYear() > 9998
                    || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= 366) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择起止日期，最多统计 366 天");
            }
            days = (int) ChronoUnit.DAYS.between(from, to) + 1;
        }
        var permissions = roles.permissions(actor);
        Long manager = actor.manager() ? actor.id() : null;
        boolean venues = permissions.contains("VENUE_VIEW");
        boolean orders = permissions.contains("ORDER_VIEW");
        if (venueId != null) {
            if (!orders || !venues || manager != null && !settings.assigned(manager, venueId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "场地不在管理范围内");
            }
            if (settings.details(venueId) == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "场地不存在");
            }
            if (days == null) days = 7;
        }
        var time = now();
        if (to == null) to = time.toLocalDate();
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
                time, days == null || !orders ? null : report(manager, venueId, time, to, days, venues, permissions.contains("FINANCE_VIEW")));
    }

    private DashboardReport report(Long manager, Long venueId, LocalDateTime time, LocalDate end,
                                   int days, boolean venues, boolean finance) {
        var start = end.minusDays(days - 1);
        var range = new DashboardReportMapper.Range(manager, venueId, venues, start.minusDays(days), start, end.plusDays(1));
        DashboardReport.Finance amounts = null;
        if (finance) {
            // 分别汇总实际收款和退款，避免失败重试、跨日退款改变原日收款。
            var received = reports.receipts(range);
            var refunded = reports.refunds(range);
            amounts = new DashboardReport.Finance(received, refunded, received.subtract(refunded));
        }
        return new DashboardReport(start, end, venueId, reports.states(manager, venueId, start, range.until(), time),
                reports.bookings(range), reports.courts(range), reports.latest(manager, venueId, finance, time),
                amounts, manager == null && venueId == null ? reports.newStudents(range) : null);
    }
}
