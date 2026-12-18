package com.campus.sports.vo;

import java.time.LocalDateTime;
import java.util.List;

public record VenueListVO(LocalDateTime now, List<VenueDayVO> items) {}
