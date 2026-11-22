package com.Brandon.ledger_service.exception;

// Input that passed bean validation but breaks a business rule
// (e.g. transferring from an account to itself).
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
