package com.campus.sports.vo;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import com.campus.sports.mapper.VenueReviewMapper.Score;

public record VenueDayVO(@JsonUnwrapped VenueVO venue, List<String> hours, Score reviews,
                         @JsonInclude(JsonInclude.Include.NON_NULL) Boolean hasCheckinStaff,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String availability) {
    public static VenueDayVO from(List<VenueVO> windows, Score reviews, Boolean staffed, String availability) {
        return new VenueDayVO(windows.get(0), windows.stream().filter(w -> w.opens() != null)
                .map(w -> w.opens() + "–" + w.closes()).toList(), reviews, staffed, availability);
    }
}
