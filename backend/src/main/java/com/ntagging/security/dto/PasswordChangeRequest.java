package com.ntagging.security.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/** 改密输入只报告字段是否存在，绝不把任一密码写入日志文本。 */
public final class PasswordChangeRequest {

    private final String currentPassword;
    private final String newPassword;

    @JsonCreator
    public PasswordChangeRequest(
            @JsonProperty("currentPassword") String currentPassword,
            @JsonProperty("newPassword") String newPassword) {
        this.currentPassword = currentPassword;
        this.newPassword = newPassword;
    }

    public String getCurrentPassword() {
        return currentPassword;
    }

    public String getNewPassword() {
        return newPassword;
    }

    @Override
    public String toString() {
        return "PasswordChangeRequest{currentPasswordPresent=" + (currentPassword != null)
                + ", newPasswordPresent=" + (newPassword != null) + '}';
    }
}
