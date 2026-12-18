package com.peoplepilot.auth;

import com.peoplepilot.audit.AuditService;
import com.peoplepilot.auth.dto.*;
import com.peoplepilot.common.exception.ApiException;
import com.peoplepilot.common.exception.ConflictException;
import com.peoplepilot.common.exception.UnauthorizedException;
import com.peoplepilot.config.JwtConfig;
import com.peoplepilot.user.*;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final JwtConfig jwtConfig;
    private final AuditService auditService;

    public AuthService(
            UserRepository userRepository,
            OrganizationRepository organizationRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            JwtConfig jwtConfig,
            AuditService auditService
    ) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.jwtConfig = jwtConfig;
        this.auditService = auditService;
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = resolveUserForLogin(request.email(), request.organizationSlug());
        if (!"ACTIVE".equalsIgnoreCase(user.getStatus()) || !user.getOrganization().isActive()) {
            throw new UnauthorizedException("Account or organization is inactive");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new UnauthorizedException("Invalid email or password");
        }

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        auditService.record(
                user.getOrganization().getId(),
                user.getId(),
                "USER_LOGIN",
                "USER",
                user.getId(),
                Map.of("email", user.getEmail())
        );

        return issueTokens(new CustomUserDetails(user));
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String normalizedSlug = request.organizationSlug().trim().toLowerCase();
        String normalizedEmail = request.email().trim().toLowerCase();

        if (organizationRepository.existsBySlug(normalizedSlug)) {
            throw new ConflictException("Organization slug '" + normalizedSlug + "' is already registered");
        }

        Organization org = new Organization();
        org.setName(request.organizationName().trim());
        org.setSlug(normalizedSlug);
        org.setActive(true);
        org = organizationRepository.save(org);

        Role hrAdminRole = roleRepository.findByName(RoleName.HR_ADMIN)
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ROLE_MISSING", "HR_ADMIN role is not initialized"));

        User user = new User();
        user.setOrganization(org);
        user.setEmail(normalizedEmail);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setStatus("ACTIVE");
        user.setRoles(Set.of(hrAdminRole));
        user = userRepository.save(user);

        auditService.record(
                org.getId(),
                user.getId(),
                "ORGANIZATION_REGISTERED",
                "ORGANIZATION",
                org.getId(),
                Map.of("slug", org.getSlug(), "adminEmail", user.getEmail())
        );

        return issueTokens(new CustomUserDetails(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse refresh(RefreshRequest request) {
        final Claims claims;
        try {
            claims = jwtService.parseClaims(request.refreshToken());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new UnauthorizedException("Invalid or expired refresh token");
        }

        if (!jwtService.isRefreshToken(claims)) {
            throw new UnauthorizedException("Token is not a valid refresh token");
        }

        UUID userId = jwtService.extractUserId(claims);
        UUID orgId = jwtService.extractOrganizationId(claims);

        User user = userRepository.findByIdAndOrganizationId(userId, orgId)
                .orElseThrow(() -> new UnauthorizedException("User account no longer exists"));

        if (!"ACTIVE".equalsIgnoreCase(user.getStatus()) || !user.getOrganization().isActive()) {
            throw new UnauthorizedException("Account or organization is inactive");
        }

        return issueTokens(new CustomUserDetails(user));
    }

    private User resolveUserForLogin(String email, String organizationSlug) {
        String normalizedEmail = email.trim().toLowerCase();
        if (organizationSlug != null && !organizationSlug.isBlank()) {
            return userRepository.findByEmailAndOrgSlug(normalizedEmail, organizationSlug.trim().toLowerCase())
                    .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        }

        List<User> matches = userRepository.findAllByEmailIgnoreCase(normalizedEmail);
        if (matches.isEmpty()) {
            throw new UnauthorizedException("Invalid email or password");
        }
        if (matches.size() > 1) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "ORG_SLUG_REQUIRED",
                    "Multiple organizations found for this email; please specify organizationSlug"
            );
        }
        return matches.get(0);
    }

    private AuthResponse issueTokens(CustomUserDetails details) {
        String accessToken = jwtService.generateAccessToken(details);
        String refreshToken = jwtService.generateRefreshToken(details);
        return new AuthResponse(
                accessToken,
                refreshToken,
                "Bearer",
                jwtConfig.getAccessExpirationMs(),
                UserSummaryDto.from(details)
        );
    }
}
