package com.iiuc.ums.shared.exception;

/**
 * Base type for expected, user-facing business rule violations.
 * The message is safe to show to the end user.
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
