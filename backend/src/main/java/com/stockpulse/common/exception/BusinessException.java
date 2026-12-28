package com.stockpulse.common.exception;

/**
 * An expected failure of a business rule. Its message is written for the end
 * user and is returned to the client as is.
 */
public class BusinessException extends RuntimeException {

    private final ErrorCode errorCode;

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
