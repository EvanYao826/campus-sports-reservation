package com.campus.sports.vo;

import com.fasterxml.jackson.annotation.JsonFormat;

public record MemberVO(@JsonFormat(shape = JsonFormat.Shape.STRING) long id, String username, String role) {
    public boolean student() {
        return "STUDENT".equals(role);
    }

    public boolean admin() {
        return "ADMIN".equals(role);
    }

    public boolean manager() {
        return "VENUE_MANAGER".equals(role);
    }
}
