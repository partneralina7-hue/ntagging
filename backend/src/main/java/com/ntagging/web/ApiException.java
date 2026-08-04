package com.ntagging.web;

import org.springframework.http.HttpStatus;

/** 可安全返回给调用方的业务异常，不携带 SQL、堆栈或内部实现细节。 */
public final class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
