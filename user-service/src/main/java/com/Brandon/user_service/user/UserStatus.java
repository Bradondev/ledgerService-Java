package com.Brandon.user_service.user;

public enum UserStatus {
    UNVERIFIED,
    VERIFIED,
    // Suspended users can no longer log in (checked in AuthService).
    SUSPENDED
}
