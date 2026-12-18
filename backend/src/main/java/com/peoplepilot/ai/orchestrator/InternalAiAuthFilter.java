package com.peoplepilot.ai.orchestrator;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.auth.CustomUserDetailsService;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.common.util.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

/**
 * Authenticates service-to-service calls on `/internal/ai/**` (X-AI-Service-Token)
 * and `/internal/mcp/**` (X-MCP-Auth), binding DB-verified user/tenant context.
 */
@Component
public class InternalAiAuthFilter extends OncePerRequestFilter {

    private final String expectedAiToken;
    private final String expectedMcpToken;
    private final CustomUserDetailsService userDetailsService;
    private final ObjectMapper objectMapper;

    public InternalAiAuthFilter(
            @Value("${peoplepilot.ai.service-token:}") String expectedAiToken,
            @Value("${peoplepilot.mcp.service-token:}") String expectedMcpToken,
            CustomUserDetailsService userDetailsService,
            ObjectMapper objectMapper
    ) {
        this.expectedAiToken = expectedAiToken;
        this.expectedMcpToken = expectedMcpToken;
        this.userDetailsService = userDetailsService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return !uri.startsWith("/internal/ai/") && !uri.startsWith("/internal/mcp/");
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {
        boolean isMcp = request.getRequestURI().startsWith("/internal/mcp/");
        String expected = isMcp ? expectedMcpToken : expectedAiToken;
        String provided = isMcp ? request.getHeader("X-MCP-Auth") : request.getHeader("X-AI-Service-Token");

        String orgHeader = request.getHeader("X-Org-Id");
        String userHeader = request.getHeader("X-User-Id");

        if (expected == null || expected.isBlank() || provided == null
                || !MessageDigest.isEqual(
                        expected.getBytes(StandardCharsets.UTF_8),
                        provided.getBytes(StandardCharsets.UTF_8))
                || orgHeader == null || userHeader == null) {
            writeUnauthorized(response, "Valid service authentication token, X-Org-Id, and X-User-Id are required");
            return;
        }

        try {
            UUID orgId = UUID.fromString(orgHeader);
            UUID userId = UUID.fromString(userHeader);
            CustomUserDetails userDetails = userDetailsService.loadByIdAndOrganization(userId, orgId);
            if (!userDetails.isEnabled()) {
                writeUnauthorized(response, "User or organization is inactive");
                return;
            }
            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    userDetails, null, userDetails.getAuthorities()
            );
            SecurityContextHolder.getContext().setAuthentication(auth);
            TenantContext.set(orgId, userId);
        } catch (Exception ex) {
            writeUnauthorized(response, "Invalid internal service caller context");
            return;
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }

    private void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.fail("UNAUTHORIZED", message, null));
    }
}
