package com.Brandon.user_service.auth.dto;

import com.Brandon.user_service.user.dto.UserResponse;

import java.time.Instant;

// Returned from register and login. The client sends `token` back as
// "Authorization: Bearer <token>" on every later request, to either service.
public record AuthResponse(String token, String tokenType, Instant expiresAt, UserResponse user) {
}
