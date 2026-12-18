package com.peoplepilot.notifications;

import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.common.util.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
@Tag(name = "Notifications", description = "Tenant- and user-scoped HR workflow notifications")
public class NotificationController {

    private final JdbcTemplate jdbcTemplate;

    public NotificationController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping
    @Operation(summary = "List notifications for the signed-in user")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> list(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        List<NotificationDto> items = jdbcTemplate.query(
                """
                SELECT id, title, message, severity, is_read, link_url, created_at
                FROM notifications
                WHERE organization_id = ? AND recipient_user_id = ?
                ORDER BY created_at DESC
                LIMIT 30
                """,
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("created_at");
                    return new NotificationDto(
                            UUID.fromString(rs.getString("id")),
                            rs.getString("title"),
                            rs.getString("message"),
                            rs.getString("severity"),
                            rs.getBoolean("is_read"),
                            rs.getString("link_url"),
                            ts != null ? ts.toInstant() : Instant.now()
                    );
                },
                orgId, caller.getUserId()
        );
        return ResponseEntity.ok(ApiResponse.ok(items));
    }

    @PostMapping("/{id}/read")
    @Operation(summary = "Mark a notification as read")
    public ResponseEntity<ApiResponse<Void>> markRead(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        int updated = jdbcTemplate.update(
                "UPDATE notifications SET is_read = TRUE WHERE id = ? AND organization_id = ? AND recipient_user_id = ?",
                id, orgId, caller.getUserId()
        );
        if (updated == 0) {
            throw new ResourceNotFoundException("Notification not found");
        }
        return ResponseEntity.ok(ApiResponse.ok(null));
    }

    public record NotificationDto(
            UUID id,
            String title,
            String message,
            String severity,
            boolean read,
            String linkUrl,
            Instant createdAt
    ) {
    }
}
