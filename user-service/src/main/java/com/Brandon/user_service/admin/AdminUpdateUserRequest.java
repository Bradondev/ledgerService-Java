package com.Brandon.user_service.admin;

import com.Brandon.user_service.user.UserStatus;
import com.Brandon.user_service.user.UserType;

// Body of PATCH /api/admin/users/{id}. Null fields are left unchanged.
public record AdminUpdateUserRequest(UserType role, UserStatus status) {
}
