package com.rainan.ledger.common;

import lombok.Getter;

/**
 * 业务异常：code 同时作为 HTTP 状态码与业务状态码（400/401/403/500）。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }
}
