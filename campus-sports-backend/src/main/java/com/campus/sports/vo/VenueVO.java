package com.campus.sports.vo;

import java.math.BigDecimal;
import java.time.LocalTime;

public record VenueVO(long id, String name, String location, String sport, String image, boolean indoor,
                        String description, String status, LocalTime opens, LocalTime closes, BigDecimal price,
                        int advanceDays, int minMinutes, int maxMinutes, int paymentMinutes, int cancelMinutes,
                        Integer checkinRadius, int checkinRevision) {}
