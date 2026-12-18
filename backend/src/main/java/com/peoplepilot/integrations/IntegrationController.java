package com.peoplepilot.integrations;

import com.peoplepilot.audit.AuditService;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.common.util.TenantContext;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import javax.sql.DataSource;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/integrations")
@Tag(name = "Integrations", description = "Organization integration mode and adapter configuration")
public class IntegrationController {

    private final IntegrationConfigRepository repository;
    private final AuditService auditService;
    private final DataSource dataSource;
    private final String aiServiceUrl;
    private final String redisHost;
    private final int redisPort;

    public IntegrationController(
            IntegrationConfigRepository repository,
            AuditService auditService,
            DataSource dataSource,
            @Value("${peoplepilot.ai.service-url:http://localhost:8001}") String aiServiceUrl,
            @Value("${spring.data.redis.host:localhost}") String redisHost,
            @Value("${spring.data.redis.port:6379}") int redisPort
    ) {
        this.repository = repository;
        this.auditService = auditService;
        this.dataSource = dataSource;
        this.aiServiceUrl = aiServiceUrl;
        this.redisHost = redisHost;
        this.redisPort = redisPort;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'IT_ADMIN')")
    @Operation(summary = "List configured integration adapters (credentials masked)")
    public ResponseEntity<ApiResponse<List<IntegrationDto>>> list() {
        UUID orgId = TenantContext.requireOrganizationId();
        List<IntegrationDto> list = repository.findByOrganizationIdOrderByProviderTypeAsc(orgId).stream()
                .map(IntegrationDto::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(list));
    }

    @PutMapping("/{providerType}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Create or update an integration adapter setting (SUPER_ADMIN only)")
    public ResponseEntity<ApiResponse<IntegrationDto>> upsert(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable String providerType,
            @Valid @RequestBody UpdateIntegrationRequest request
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        String normalizedType = providerType.trim().toUpperCase();

        IntegrationConfig config = repository.findByOrganizationIdAndProviderType(orgId, normalizedType)
                .orElseGet(() -> {
                    IntegrationConfig created = new IntegrationConfig();
                    created.setOrganizationId(orgId);
                    created.setProviderType(normalizedType);
                    return created;
                });

        config.setProviderName(request.providerName().trim());
        config.setMode(request.mode().trim().toUpperCase());
        config.setEnabled(request.enabled());
        config = repository.saveAndFlush(config);

        auditService.record(
                orgId,
                caller.getUserId(),
                "INTEGRATION_UPDATED",
                "INTEGRATION",
                config.getId(),
                Map.of("providerType", normalizedType, "mode", config.getMode(), "enabled", config.isEnabled())
        );

        return ResponseEntity.ok(ApiResponse.ok(IntegrationDto.from(config)));
    }

    @GetMapping("/system-health")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'IT_ADMIN')")
    @Operation(summary = "Verify real connectivity status for infrastructure dependencies")
    public ResponseEntity<ApiResponse<List<SystemConnectionStatus>>> systemHealth() {
        String dbName = "Database";
        String dbStatus = "NOT_CONNECTED";
        String dbDetail = "Unable to open database connection";
        try (Connection conn = dataSource.getConnection()) {
            dbName = conn.getMetaData().getDatabaseProductName();
            dbStatus = "CONNECTED";
            dbDetail = dbName + " " + conn.getMetaData().getDatabaseProductVersion();
        } catch (Exception ex) {
            dbDetail = ex.getClass().getSimpleName();
        }

        String redisStatus = "NOT_CONNECTED";
        String redisDetail = redisHost + ":" + redisPort + " unreachable";
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(redisHost, redisPort), 500);
            redisStatus = "CONNECTED";
            redisDetail = "Reachable on " + redisHost + ":" + redisPort;
        } catch (Exception ignored) {
            // Leave honestly as NOT_CONNECTED when Redis is not running
        }

        String aiStatus = "NOT_CONNECTED";
        String aiDetail = aiServiceUrl + " unreachable";
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(700)).build();
            HttpRequest req = HttpRequest.newBuilder(URI.create(aiServiceUrl + "/health"))
                    .timeout(Duration.ofMillis(700))
                    .GET()
                    .build();
            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                aiStatus = "CONNECTED";
                aiDetail = "FastAPI orchestration service UP (" + aiServiceUrl + ")";
            }
        } catch (Exception ignored) {
            // Leave honestly as NOT_CONNECTED when AI service is stopped
        }

        return ResponseEntity.ok(ApiResponse.ok(List.of(
                new SystemConnectionStatus("Database (" + dbName + ")", dbStatus, dbDetail),
                new SystemConnectionStatus("Redis Cache", redisStatus, redisDetail),
                new SystemConnectionStatus("AI Orchestration Service", aiStatus, aiDetail)
        )));
    }

    public record SystemConnectionStatus(String component, String status, String detail) {
    }

    public record UpdateIntegrationRequest(
            @NotBlank String providerName,
            @NotBlank String mode,
            boolean enabled
    ) {
    }

    public record IntegrationDto(
            UUID id,
            String providerType,
            String providerName,
            String mode,
            boolean enabled,
            boolean credentialsConfigured,
            Instant updatedAt
    ) {
        public static IntegrationDto from(IntegrationConfig c) {
            return new IntegrationDto(
                    c.getId(),
                    c.getProviderType(),
                    c.getProviderName(),
                    c.getMode(),
                    c.isEnabled(),
                    c.getConfigEncryptedJson() != null && !c.getConfigEncryptedJson().isBlank(),
                    c.getUpdatedAt()
            );
        }
    }
}
