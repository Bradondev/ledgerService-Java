package com.Brandon.user_service.security;

import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

public final class CurrentUser {

    private CurrentUser() {
    }

    // The JWT subject is the user's id (see JwtService.issue).
    public static UUID id(Jwt jwt) {
        return UUID.fromString(jwt.getSubject());
    }
}
