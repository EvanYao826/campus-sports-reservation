package com.campus.sports.service;

import com.campus.sports.entity.PriceRule;
import com.campus.sports.entity.TimeBlock;
import com.campus.sports.vo.SlotVO;
import com.campus.sports.vo.VenueVO;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SlotCalculatorTest {
    private static final LocalDate DAY = LocalDate.of(2027, 5, 1);
    private static final LocalTime OPEN = LocalTime.of(9, 0);
    private static final LocalTime CLOSE = OPEN.plusHours(2);
    private static final PriceRule PRICE = new PriceRule(1, OPEN, CLOSE, new BigDecimal("15.01"));
    private static final VenueVO VENUE = new VenueVO(1, "一号场", "东区", "网球", "tennis", false,
            "", "OPEN", OPEN, CLOSE, PRICE.unitPrice(), 7, 60, 120, 10, 120, 100, 1);

    private List<SlotVO> slots(List<TimeBlock> blocks, PriceRule... prices) {
        return new SlotCalculator(7, DAY.atStartOfDay(), blocks, List.of(prices)).slots(VENUE, DAY, 60);
    }

    @Test
    void roundsOnlyAfterCombiningRates() {
        var middle = OPEN.plusMinutes(30);
        var first = new PriceRule(1, OPEN, middle, new BigDecimal("10.01"));
        var second = new PriceRule(1, middle, CLOSE, PRICE.unitPrice());
        var slots = slots(List.of(), first, second);
        assertEquals(new BigDecimal("12.51"), slots.get(0).amount());
        assertEquals(new BigDecimal("15.01"), slots.get(1).amount());
        assertEquals(DAY.atTime(CLOSE), slots.get(2).end());
    }

    @Test
    void rejectsMissingOrAmbiguousPrices() {
        assertEquals("未定价", slots(List.of()).get(0).reason());
        assertEquals("未定价", slots(List.of(), PRICE, PRICE).get(0).reason());
    }

    @Test
    void allowsBookingAtMaintenanceEnd() {
        var maintenance = new TimeBlock(1, 0, DAY.atTime(OPEN), DAY.atTime(10, 0));
        var slots = slots(List.of(maintenance), PRICE);
        assertEquals("维护中", slots.get(1).reason());
        assertNull(slots.get(2).reason());
    }

    @Test
    void countsOnlyAdjacentBookingsOnTheSameCourt() {
        var before = new TimeBlock(1, 7, DAY.atTime(8, 0), DAY.atTime(9, 0));
        var after = new TimeBlock(1, 7, DAY.atTime(10, 0), DAY.atTime(11, 0));
        var other = new TimeBlock(2, 7, after.startTime(), after.endTime());
        assertEquals("连续超时", slots(List.of(before, after), PRICE).get(0).reason());
        var slots = slots(List.of(before, other), PRICE);
        assertNull(slots.get(0).reason());
        assertEquals("已有预约", slots.get(1).reason());
    }

    @Test
    void followsTheFullChainOfShortBookings() {
        var first = new TimeBlock(1, 7, DAY.atTime(7, 30), DAY.atTime(8, 0));
        var second = new TimeBlock(1, 7, DAY.atTime(8, 0), DAY.atTime(8, 30));
        var third = new TimeBlock(1, 7, DAY.atTime(8, 30), DAY.atTime(9, 0));
        assertEquals("连续超时", slots(List.of(first, second, third), PRICE).get(0).reason());
        assertNull(slots(List.of(second, third), PRICE).get(0).reason());
    }
}
