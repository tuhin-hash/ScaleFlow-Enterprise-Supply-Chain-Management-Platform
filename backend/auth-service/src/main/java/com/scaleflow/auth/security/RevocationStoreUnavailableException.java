package com.scaleflow.auth.security;

/**
 * Thrown when the distributed Redis JWT revocation store is unreachable and revocation state cannot be verified.
 * Authentication fails closed (HTTP 503) rather than silently accepting potentially revoked tokens.
 */
public class RevocationStoreUnavailableException extends RuntimeException {

    public RevocationStoreUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
