package com.iiuc.ums.shared.exception;

public class DuplicateEmailException extends BusinessException {

    public DuplicateEmailException() {
        super("An account with this email address already exists.");
    }
}
