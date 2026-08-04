package com.ntagging.security.dto;

/** 前端提交写请求所需的 CSRF Header 名称和一次 Token。 */
public record CsrfResponse(String headerName, String token) {
}
