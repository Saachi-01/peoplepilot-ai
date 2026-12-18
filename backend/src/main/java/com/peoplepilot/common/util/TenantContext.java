package com.peoplepilot.common.util;

import java.util.UUID;

/**
 * Thread-local holder for the authenticated tenant (organization) and user ID.
 * Populated by JwtAuthenticationFilter and cleared at the end of every request.
 */
public final class TenantContext {

    private static final ThreadLocal<UUID> ORG_ID = new ThreadLocal<>();
    private static final ThreadLocal<UUID> USER_ID = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(UUID organizationId, UUID userId) {
        ORG_ID.set(organizationId);
        USER_ID.set(userId);
    }

    public static UUID getOrganizationId() {
        return ORG_ID.get();
    }

    public static UUID requireOrganizationId() {
        UUID orgId = ORG_ID.get();
        if (orgId == null) {
            throw new IllegalStateException("Missing organization context for authenticated request");
        }
        return orgId;
    }

    public static UUID getUserId() {
        return USER_ID.get();
    }

    public static UUID requireUserId() {
        UUID userId = USER_ID.get();
        if (userId == null) {
            throw new IllegalStateException("Missing user context for authenticated request");
        }
        return userId;
    }

    public static void clear() {
        ORG_ID.remove();
        USER_ID.remove();
    }
}
