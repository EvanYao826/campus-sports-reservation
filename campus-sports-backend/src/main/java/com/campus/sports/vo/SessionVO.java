package com.campus.sports.vo;

public record SessionVO(MemberVO user, String csrf, boolean profileRequired, boolean demoCodes, boolean demoCheckin,
                        boolean demoPayment, java.time.LocalDateTime now) {}
