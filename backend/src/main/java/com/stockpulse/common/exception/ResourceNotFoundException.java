package com.stockpulse.common.exception;

public class ResourceNotFoundException extends BusinessException {

    public ResourceNotFoundException(String resource, Object identifier) {
        super(ErrorCode.NOT_FOUND, resource + " not found: " + identifier);
    }
}
