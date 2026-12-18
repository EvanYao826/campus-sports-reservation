package com.campus.sports.vo;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.util.List;

public record VenueDayVO(@JsonUnwrapped VenueVO venue, List<String> hours) {
    public static VenueDayVO from(List<VenueVO> windows) {
        return new VenueDayVO(windows.get(0), windows.stream().filter(w -> w.opens() != null)
                .map(w -> w.opens() + "–" + w.closes()).toList());
    }
}
