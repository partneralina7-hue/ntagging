package com.ntagging.security.dto;

/** 预期认证错误的最小安全响应，不包含异常细节或堆栈。 */
public record ErrorResponse(String message) {
}
