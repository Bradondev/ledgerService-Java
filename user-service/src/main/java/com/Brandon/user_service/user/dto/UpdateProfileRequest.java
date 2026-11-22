package com.Brandon.user_service.user.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Body of PATCH /api/users/me. Null fields are left unchanged.
public record UpdateProfileRequest(
        @Size(min = 1, max = 100, message = "displayName must be 1-100 characters")
        String displayName,

        @Pattern(regexp = "^[A-Z]{3}$", message = "baseCurrency must be a 3-letter ISO code")
        String baseCurrency
) {
}
