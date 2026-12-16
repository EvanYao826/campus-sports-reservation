package com.campus.sports.vo;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record SlotVO(LocalDateTime start, LocalDateTime end, BigDecimal amount, String reason, List<BigDecimal> rates) {}
