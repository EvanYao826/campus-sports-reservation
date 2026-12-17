package com.campus.sports.utils;

import java.nio.charset.StandardCharsets;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

public final class AccountRules {
    private AccountRules() {}

    public static String username(String raw) {
        String name = raw == null ? "" : raw.strip();
        if (!name.matches("[a-zA-Z0-9_一-龥]{2,24}") || name.matches("[0-9]+")) {
            throw new ResponseStatusException(BAD_REQUEST, "用户名为 2–24 位中文、字母、数字或下划线，不能为纯数字");
        }
        return name;
    }

    public static void checkPassword(String password) {
        if (password == null || password.isBlank() || password.length() < 8
                || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(BAD_REQUEST, "密码至少 8 位且不超过 72 字节");
        }
    }
}
