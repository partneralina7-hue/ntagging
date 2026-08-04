package com.ntagging.security;

import java.util.Locale;

/** 登录、首次初始化和改密共用的管理员凭据规范，禁止三个入口各自维护不同规则。 */
public final class AdminCredentialPolicy {

    private AdminCredentialPolicy() {
    }

    public static String normalizeUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isValidUsername(String username) {
        String normalized = normalizeUsername(username);
        return !normalized.isEmpty() && normalized.length() <= 100;
    }

    /** 登录候选密码进入 BCrypt 前必须满足其 72 字节边界和既有 ASCII 凭据约定。 */
    public static boolean isSupportedLoginPassword(String password) {
        if (password == null || password.isEmpty() || password.length() > 72) {
            return false;
        }
        for (int index = 0; index < password.length(); index++) {
            char character = password.charAt(index);
            if (character < 0x21 || character > 0x7E) {
                return false;
            }
        }
        return true;
    }

    public static boolean isStrongPassword(String password) {
        if (password == null || password.length() < 12 || password.length() > 72) {
            return false;
        }
        boolean uppercase = false;
        boolean lowercase = false;
        boolean digit = false;
        boolean special = false;
        for (int index = 0; index < password.length(); index++) {
            char character = password.charAt(index);
            // U+0021～U+007E 保证无空格、无非 ASCII，且 Java 字符数等于 BCrypt 接收的 UTF-8 字节数。
            if (character < 0x21 || character > 0x7E) {
                return false;
            }
            uppercase |= character >= 'A' && character <= 'Z';
            lowercase |= character >= 'a' && character <= 'z';
            digit |= character >= '0' && character <= '9';
            special |= !(character >= 'A' && character <= 'Z')
                    && !(character >= 'a' && character <= 'z')
                    && !(character >= '0' && character <= '9');
        }
        return uppercase && lowercase && digit && special;
    }
}
