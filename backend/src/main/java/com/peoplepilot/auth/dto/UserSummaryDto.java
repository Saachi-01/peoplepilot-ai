package com.peoplepilot.auth.dto;

import com.peoplepilot.auth.CustomUserDetails;

import java.util.List;
import java.util.UUID;

public record UserSummaryDto(
        UUID id,
        UUID organizationId,
        String organizationName,
        String organizationSlug,
        String email,
        String fullName,
        List<String> roles
) {
    public static UserSummaryDto from(CustomUserDetails details) {
        List<String> roles = details.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .toList();
        return new UserSummaryDto(
                details.getUserId(),
                details.getOrganizationId(),
                details.getOrganizationName(),
                details.getOrganizationSlug(),
                details.getUsername(),
                details.getFullName(),
                roles
        );
    }
}
