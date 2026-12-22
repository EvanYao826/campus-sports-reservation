package com.campus.sports.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class VenueSettings {
    private VenueSettings() {}

    public record Category(String name, String image) {}
    public record CategoryItem(long id, String name, String image, long venueCount) {}
    public record Details(Long categoryId, String name, String location, Boolean indoor, String description, String image,
                          Integer revision) {}
    public record Weekly(Integer weekDay, LocalTime startTime, LocalTime endTime) {}
    public record Special(LocalDate specialDate, LocalTime startTime, LocalTime endTime) {}
    public record Calendar(Integer revision, List<Weekly> weekly, List<Special> special) {}
    public record Rate(String dayType, LocalDate effectiveDate, LocalDate endDate, LocalTime startTime,
                       LocalTime endTime, BigDecimal unitPrice) {}
    public record Prices(Integer revision, String pricingType, List<Rate> rates) {}
    public record Policy(Integer revision, Integer advanceDays, Integer minMinutes, Integer maxMinutes,
                         Integer paymentMinutes, Integer cancelMinutes) {}
    public record Configuration(Details details, Calendar schedule, Prices prices, Policy policy) {}
    public record Created(long id) {}
}
