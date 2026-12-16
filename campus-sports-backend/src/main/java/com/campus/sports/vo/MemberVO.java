package com.campus.sports.vo;

public record MemberVO(long id, String username, String role) {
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
