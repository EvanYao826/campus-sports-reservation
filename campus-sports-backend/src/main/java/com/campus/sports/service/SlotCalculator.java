package com.campus.sports.service;

import com.campus.sports.entity.PriceRule;
import com.campus.sports.entity.TimeBlock;
import com.campus.sports.vo.SlotVO;
import com.campus.sports.vo.VenueVO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

record SlotCalculator(long user, LocalDateTime now, List<TimeBlock> blocks, List<PriceRule> prices) {
    private static final int STEP = 30;

    List<SlotVO> slots(VenueVO venue, LocalDate day, int minutes) {
        var slots = new ArrayList<SlotVO>();
        var close = day.atTime(venue.closes());
        for (var start = day.atTime(venue.opens()); !start.plusMinutes(minutes).isAfter(close); start = start.plusMinutes(STEP)) {
            var end = start.plusMinutes(minutes);
            String reason = unavailable(venue, start, end);
            var rates = new ArrayList<BigDecimal>();
            for (var t = start; t.isBefore(end); t = t.plusMinutes(STEP)) {
                BigDecimal price = hourlyPrice(venue, t);
                if (price != null) rates.add(price);
                else if (reason == null) reason = "未定价";
            }
            // 每段为半小时，先汇总小时单价再折算，避免逐段舍入带来误差。
            BigDecimal total = rates.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
            slots.add(new SlotVO(start, end, total, reason, rates));
        }
        return slots;
    }

    private BigDecimal hourlyPrice(VenueVO venue, LocalDateTime start) {
        if (venue.price() != null && venue.price().signum() == 0) return BigDecimal.ZERO;
        var from = start.toLocalTime();
        var to = start.plusMinutes(STEP).toLocalTime();
        BigDecimal match = null;
        for (PriceRule price : prices) {
            if (from.isBefore(price.startTime()) || to.isAfter(price.endTime())) continue;
            if (match != null) return null; // 多条规则同时生效时禁止按任意一条收费。
            match = price.unitPrice();
        }
        return match;
    }

    private String unavailable(VenueVO venue, LocalDateTime start, LocalDateTime end) {
        if (!"OPEN".equals(venue.status())) return "暂停预约";
        if (venue.checkinRadius() == null) return "场地尚未配置签到范围";
        if (!start.isAfter(now)) return "已过时";
        var left = start;
        var right = end;
        for (TimeBlock block : blocks) {
            if (block.startTime().isBefore(end) && block.endTime().isAfter(start)) {
                if (block.userId() == 0) return "维护中";
                return block.userId() == user ? "已有预约" : "已约满";
            }
        }
        // 最短时长可小于连续上限的一半，需要沿两侧找到整条连续预约链。
        boolean extended;
        do {
            extended = false;
            for (TimeBlock block : blocks) {
                if (user == 0 || block.userId() != user || block.venueId() != venue.id()) continue;
                if (block.endTime().equals(left)) {
                    left = block.startTime();
                    extended = true;
                }
                if (block.startTime().equals(right)) {
                    right = block.endTime();
                    extended = true;
                }
            }
        } while (extended);
        return Duration.between(left, right).toMinutes() > venue.maxMinutes() ? "连续超时" : null;
    }
}
