package com.llmgateway.exception;

import lombok.Getter;

@Getter
public class GatewayException extends RuntimeException {

    private final int status;
    private final String code;

    public GatewayException(String code, int status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public GatewayException(String code, int status, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.status = status;
    }
    
}
