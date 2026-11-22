package com.Brandon.user_service.user;

// Stored as text in users.user_type and copied into the JWT "role" claim,
// which is how both services decide what a request is allowed to do.
public enum UserType {
    NORMAL,
    ADMIN
}
