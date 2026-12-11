package com.Brandon.ledger_service.exception;

// Generic 404 for anything other than accounts (which keep their own type).
// Also used when a record exists but belongs to another user, so the API
// never confirms that someone else's id is real.
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resource, Object id) {
        super(resource + " not found: " + id);
    }
}
