package com.Brandon.ledger_service.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public final class CurrentUser {

    private CurrentUser() {
    }

    // user-service puts the user's id in the JWT subject.
    public static UUID id(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
