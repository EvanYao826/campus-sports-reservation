package com.campus.sports.vo;

import java.util.List;

public record ScheduleVO(VenueVO venue, List<SlotVO> slots) {}
