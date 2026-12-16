package com.campus.sports.utils;

import java.util.UUID;

public final class OrderNumbers {
    private OrderNumbers() {}

    public static String next() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
