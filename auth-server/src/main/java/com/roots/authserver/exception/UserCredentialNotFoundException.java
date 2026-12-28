package com.roots.authserver.exception;

public class UserCredentialNotFoundException extends RuntimeException {

    public UserCredentialNotFoundException(String message) {
        super(message);
    }
}
