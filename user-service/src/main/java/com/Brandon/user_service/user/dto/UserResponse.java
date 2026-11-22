package com.Brandon.user_service.user.dto;

import com.Brandon.user_service.user.User;
import com.Brandon.user_service.user.UserStatus;
import com.Brandon.user_service.user.UserType;

import java.time.Instant;
import java.util.UUID;

// API-facing view of a user. Never includes the password hash.
public record UserResponse(
        UUID id,
        String email,
        String displayName,
        UserType role,
        UserStatus status,
        String baseCurrency,
        Instant createdAt,
        Instant lastLoginAt
) {
    public static UserResponse fromEntity(User user) {
        return new UserResponse(
                user.getId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getUserType(),
                user.getUserStatus(),
                user.getBaseCurrency(),
                user.getCreatedAt(),
                user.getLastLoginAt()
        );
    }
}
