package com.Brandon.user_service.exception;

import java.time.Instant;

// Same error shape as ledger-service, so the frontend handles both alike.
public record ErrorResponse(Instant timestamp, int status, String error, String message) {

    public ErrorResponse(int status, String error, String message) {
        this(Instant.now(), status, error, message);
    }
}
