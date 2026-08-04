package com.ntagging.security.dto;

/** 管理员响应只返回字符串 ID 与用户名，不暴露实体或密码摘要。 */
public record AdminSessionResponse(String id, String username) {
}
