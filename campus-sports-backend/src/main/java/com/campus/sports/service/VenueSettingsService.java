package com.campus.sports.service;

import com.campus.sports.dto.VenueSettings.*;
import com.campus.sports.mapper.VenueMapper;
import com.campus.sports.mapper.VenueSettingsMapper;
import com.campus.sports.vo.MemberVO;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class VenueSettingsService {
    private static final Set<String> IMAGES = Set.of("badminton", "basketball", "pingpong", "tennis", "track", "campus");
    private final VenueSettingsMapper settings;
    private final VenueMapper venues;
    private final RoleService roles;

    public VenueSettingsService(VenueSettingsMapper settings, VenueMapper venues, RoleService roles) {
        this.settings = settings;
        this.venues = venues;
        this.roles = roles;
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new ResponseStatusException(BAD_REQUEST, message);
    }

    private static String text(String value, int limit) {
        require(value != null && !value.isBlank() && value.strip().length() <= limit, "请填写必填项并检查文字长度");
        return value.strip();
    }

    public List<CategoryItem> categories(MemberVO actor) {
        roles.checkAdmin(actor);
        return settings.categories();
    }

    public Created category(MemberVO actor, Long id, Category input) {
        roles.lockAdmin(actor);
        var item = new Category(text(input.name(), 64), input.image());
        require(!"全部".equals(item.name()) && item.image() != null && IMAGES.contains(item.image()), "请检查分类名称与配图");
        try {
            if (id == null) {
                id = settings.nextCategory();
                settings.createCategory(id, item);
            } else {
                if (!settings.hasCategory(id)) throw new ResponseStatusException(NOT_FOUND, "分类不存在");
                settings.updateCategory(id, item);
            }
            return new Created(id);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT, "已有同名分类");
        }
    }

    public void remove(MemberVO actor, long id) {
        roles.lockAdmin(actor);
        if (settings.deleteCategory(id) == 0) throw new ResponseStatusException(CONFLICT, "分类仍有关联场地或已删除");
    }

    public Created venue(MemberVO actor, Long id, Details input, MultipartFile photo) {
        roles.checkAdmin(actor);
        byte[] content = photo == null ? null : VenuePhoto.validateAndEncode(photo);
        roles.lockAdmin(actor);
        require(input.categoryId() != null && settings.hasCategory(input.categoryId()), "请选择有效分类");
        String previous = null;
        String oldLocation = null;
        if (id != null) {
            lock(id);
            var details = settings.details(id);
            if (!details.revision().equals(input.revision())) {
                throw new ResponseStatusException(CONFLICT, "场地资料已变更，请核对最新值后再保存");
            }
            previous = details.image();
            oldLocation = details.location();
        }
        String image = input.image();
        if (content != null) {
            image = "upload-" + UUID.randomUUID();
        } else {
            // 仅允许沿用本场地已保存的上传图片。
            require(image == null || IMAGES.contains(image) || image.equals(previous), "请选择有效配图");
        }
        require(input.indoor() != null && input.description() != null && input.description().length() <= 1000,
                "请指定室内或室外，简介不超过 1000 字");
        var item = new Details(input.categoryId(), text(input.name(), 128), text(input.location(), 255),
                input.indoor(), input.description().strip(), image, input.revision());
        if (id == null) {
            id = settings.nextVenue();
            settings.createVenue(id, item);
            for (int day = 1; day <= 7; day++) {
                settings.addWeekly(id, new Weekly(day, LocalTime.of(8, 0), LocalTime.of(22, 0)));
            }
        } else {
            checkRevision(settings.updateVenue(id, item));
            if (!item.location().equals(oldLocation)) settings.notifyAddressChange(id);
            if (previous != null && previous.startsWith("upload-") && !previous.equals(image)) {
                settings.removePhoto(id);
            }
        }
        if (content != null) settings.addPhoto(id, image, content);
        return new Created(id);
    }

    private void lock(long id) {
        if (venues.lock(id) == null) throw new ResponseStatusException(NOT_FOUND, "场地不存在");
    }

    private void check(MemberVO actor, long id, String permission) {
        roles.require(actor, permission);
        if (actor.manager() && !settings.assigned(actor.id(), id)) {
            throw new ResponseStatusException(FORBIDDEN, "未获授权管理该场地");
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Configuration configuration(MemberVO actor, long id) {
        check(actor, id, "VENUE_VIEW");
        var details = settings.details(id);
        if (details == null) throw new ResponseStatusException(NOT_FOUND, "场地不存在");
        var revisions = settings.revisions(id);
        return new Configuration(details, new Calendar(revisions.scheduleRevision(), settings.weekly(id), settings.special(id)),
                new Prices(revisions.pricesRevision(), settings.pricingType(id), settings.rates(id)), settings.policy(id));
    }

    private static void checkRevision(int updated) {
        if (updated != 1) throw new ResponseStatusException(CONFLICT, "配置已被修改，请核对最新值后再保存");
    }

    private static boolean aligned(LocalTime time) {
        return time != null && time.toSecondOfDay() % 1800 == 0 && time.getNano() == 0;
    }

    private static void interval(LocalTime start, LocalTime end) {
        require(aligned(start) && aligned(end) && start.isBefore(end), "时间须为整点或半点，结束时间须晚于开始时间");
    }

    private static boolean date(LocalDate day) {
        return day != null && day.getYear() >= 1000 && day.getYear() <= 9999;
    }

    public void schedule(MemberVO actor, long id, Calendar input) {
        lock(id);
        check(actor, id, "VENUE_SCHEDULE");
        require(input.weekly() != null && input.weekly().size() <= 336 && input.special() != null
                && input.special().size() <= 366, "请检查周历和特殊日期数量");
        var weekly = new ArrayList<Weekly>();
        for (var w : input.weekly()) {
            require(w != null && w.weekDay() != null && w.weekDay() >= 1 && w.weekDay() <= 7, "请选择有效星期");
            interval(w.startTime(), w.endTime());
        }
        // 相接的开放区间合并，允许学生跨越分界点预约。
        var sorted = input.weekly().stream().sorted(Comparator.comparing(Weekly::weekDay)
                .thenComparing(Weekly::startTime)).toList();
        for (var w : sorted) {
            var last = weekly.isEmpty() ? null : weekly.get(weekly.size() - 1);
            if (last != null && last.weekDay().equals(w.weekDay())) {
                require(!w.startTime().isBefore(last.endTime()), "同一天的开放时间不能重叠");
                if (w.startTime().equals(last.endTime())) {
                    weekly.set(weekly.size() - 1, new Weekly(w.weekDay(), last.startTime(), w.endTime()));
                    continue;
                }
            }
            weekly.add(w);
        }
        var dates = new HashSet<LocalDate>();
        for (var s : input.special()) {
            require(s != null && date(s.specialDate()) && dates.add(s.specialDate()), "特殊日期无效或重复");
            if (s.startTime() != null || s.endTime() != null) interval(s.startTime(), s.endTime());
        }
        checkRevision(settings.advanceSchedule(id, input.revision()));
        settings.clearWeekly(id);
        settings.clearSpecial(id);
        weekly.forEach(w -> settings.addWeekly(id, w));
        input.special().forEach(s -> settings.addSpecial(id, s));
    }

    private static boolean applies(Rate rate, LocalDate day) {
        return "ALL".equals(rate.dayType()) || "WEEKDAY".equals(rate.dayType()) == (day.getDayOfWeek().getValue() <= 5);
    }

    private static boolean overlap(Rate a, Rate b) {
        if (!a.startTime().isBefore(b.endTime()) || !b.startTime().isBefore(a.endTime())) return false;
        LocalDate day = a.effectiveDate().isAfter(b.effectiveDate()) ? a.effectiveDate() : b.effectiveDate();
        // 共同有效期内最多检查一周即可覆盖所有星期。
        for (int i = 0; i < 7; i++, day = day.plusDays(1)) {
            if (a.endDate() != null && day.isAfter(a.endDate()) || b.endDate() != null && day.isAfter(b.endDate())) break;
            if (applies(a, day) && applies(b, day)) return true;
        }
        return false;
    }

    public void prices(MemberVO actor, long id, Prices input) {
        lock(id);
        check(actor, id, "VENUE_PRICE");
        require("FREE".equals(input.pricingType()) || "PAID".equals(input.pricingType()), "请选择收费方式");
        var rates = input.rates();
        require(rates != null && rates.size() <= 200, "价格规则最多 200 条");
        for (int i = 0; i < rates.size(); i++) {
            Rate r = rates.get(i);
            require(r != null && r.dayType() != null && Set.of("ALL", "WEEKDAY", "WEEKEND").contains(r.dayType()),
                    "请选择适用日期类型");
            interval(r.startTime(), r.endTime());
            require(date(r.effectiveDate()) && (r.endDate() == null || date(r.endDate())
                    && !r.endDate().isBefore(r.effectiveDate())), "价格有效期不正确");
            require(r.unitPrice() != null && r.unitPrice().signum() > 0 && r.unitPrice().scale() <= 2
                    && r.unitPrice().compareTo(new BigDecimal("999999.99")) <= 0, "小时单价须为 0.01 至 999999.99 元，最多两位小数");
            for (int j = 0; j < i; j++) require(!overlap(r, rates.get(j)), "同一时段不能命中多条价格规则");
        }
        checkRevision(settings.updatePricingType(id, input.pricingType(), input.revision()));
        settings.clearRates(id);
        rates.forEach(r -> settings.addRate(id, r));
    }

    private static boolean within(Integer n, int min, int max) {
        return n != null && n >= min && n <= max;
    }

    public void policy(MemberVO actor, long id, Policy p) {
        roles.lockAdmin(actor);
        lock(id);
        require(within(p.advanceDays(), 0, 30) && within(p.paymentMinutes(), 1, 120)
                && within(p.cancelMinutes(), 0, 10080), "请检查提前预约天数、支付和取消期限");
        require(within(p.minMinutes(), 30, 720) && within(p.maxMinutes(), p.minMinutes(), 720)
                && p.minMinutes() % 30 == 0 && p.maxMinutes() % 30 == 0, "时长须为 30 分钟的倍数，范围 30–720 分钟且最短不能大于最长");
        checkRevision(settings.updatePolicy(id, p));
    }
}
