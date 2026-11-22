package com.Brandon.ledger_service.exception;

import org.springframework.http.HttpStatus;

// A third-party API (Plaid, Frankfurter) failed or isn't configured.
// Carries its own status: 502 when the upstream call failed, 503 when the
// integration isn't set up at all.
public class ExternalServiceException extends RuntimeException {

    private final HttpStatus status;

    public ExternalServiceException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
