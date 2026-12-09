package com.roots.authserver.exception;

/**
 * A validated Google identity could not be resolved to a local account, for example
 * because its email is unverified or required claims are missing. The login failure
 * handler answers every case with the same generic redirect
 * ({@code /sso/login?e=social_login_failed}) — the specific reason goes to the log only.
 */
public class SocialLoginException extends RuntimeException {
    public SocialLoginException(String message) {
        super(message);
    }

    public SocialLoginException(String message, Throwable cause) {
        super(message, cause);
    }
}
