package com.peoplepilot.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Organization name is required")
        @Size(min = 2, max = 120, message = "Organization name must be between 2 and 120 characters")
        String organizationName,

        @NotBlank(message = "Organization slug is required")
        @Pattern(regexp = "^[a-z0-9-]+$", message = "Slug may only contain lowercase letters, numbers, and hyphens")
        @Size(min = 2, max = 60)
        String organizationSlug,

        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 150)
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Valid email is required")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
        String password
) {
}
