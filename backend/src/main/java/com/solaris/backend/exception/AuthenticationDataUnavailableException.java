package com.solaris.backend.exception;

public class AuthenticationDataUnavailableException extends RuntimeException {
    public AuthenticationDataUnavailableException(Throwable cause) {
        super("Authentication data is temporarily unavailable", cause);
    }
}
