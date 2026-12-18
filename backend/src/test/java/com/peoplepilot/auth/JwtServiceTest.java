package com.peoplepilot.auth;

import com.peoplepilot.config.JwtConfig;
import com.peoplepilot.user.Organization;
import com.peoplepilot.user.Role;
import com.peoplepilot.user.RoleName;
import com.peoplepilot.user.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private JwtService jwtService;
    private CustomUserDetails userDetails;

    @BeforeEach
    void setUp() {
        JwtConfig config = new JwtConfig();
        config.setSecret("unit-test-secret-key-with-more-than-32-characters-12345");
        config.setAccessExpirationMs(60_000L);
        config.setRefreshExpirationMs(300_000L);
        jwtService = new JwtService(config);

        Organization org = new Organization();
        org.setId(UUID.randomUUID());
        org.setName("Acme Test");
        org.setSlug("acme-test");
        org.setActive(true);

        Role hrRole = new Role();
        hrRole.setId(UUID.randomUUID());
        hrRole.setName(RoleName.HR_ADMIN);

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setOrganization(org);
        user.setEmail("hr@acme-test.com");
        user.setFullName("HR Test");
        user.setPasswordHash("hashed");
        user.setStatus("ACTIVE");
        user.setRoles(Set.of(hrRole));

        userDetails = new CustomUserDetails(user);
    }

    @Test
    void generatesAndParsesAccessTokenWithTenantClaims() {
        String token = jwtService.generateAccessToken(userDetails);
        Claims claims = jwtService.parseClaims(token);

        assertThat(jwtService.isAccessToken(claims)).isTrue();
        assertThat(jwtService.isRefreshToken(claims)).isFalse();
        assertThat(jwtService.extractUserId(claims)).isEqualTo(userDetails.getUserId());
        assertThat(jwtService.extractOrganizationId(claims)).isEqualTo(userDetails.getOrganizationId());
    }

    @Test
    void generatesRefreshTokenDistinctFromAccessToken() {
        String refresh = jwtService.generateRefreshToken(userDetails);
        Claims claims = jwtService.parseClaims(refresh);

        assertThat(jwtService.isRefreshToken(claims)).isTrue();
        assertThat(jwtService.isAccessToken(claims)).isFalse();
    }

    @Test
    void rejectsTamperedToken() {
        String token = jwtService.generateAccessToken(userDetails) + "tamper";
        assertThatThrownBy(() -> jwtService.parseClaims(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void failsFastWhenJwtSecretMissingOrTooShort() {
        JwtConfig blankConfig = new JwtConfig();
        blankConfig.setSecret("   ");
        assertThatThrownBy(() -> new JwtService(blankConfig))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET");

        JwtConfig shortConfig = new JwtConfig();
        shortConfig.setSecret("too-short");
        assertThatThrownBy(() -> new JwtService(shortConfig))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
