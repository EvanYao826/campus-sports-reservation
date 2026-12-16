package com.campus.sports.entity;

import java.math.BigDecimal;
import java.time.LocalTime;

public record PriceRule(LocalTime startTime, LocalTime endTime, BigDecimal unitPrice) {}
