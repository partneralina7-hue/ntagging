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
            uppercase |= Character.isUpperCase(character);
            lowercase |= Character.isLowerCase(character);
            digit |= Character.isDigit(character);
            special |= !Character.isLetterOrDigit(character);
        }
        return uppercase && lowercase && digit && special;
    }
}
