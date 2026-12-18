package com.peoplepilot.auth;

import com.peoplepilot.user.Organization;
import com.peoplepilot.user.User;
import com.peoplepilot.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;

    @Test
    void rejectsAmbiguousEmailAcrossMultipleOrganizations() {
        CustomUserDetailsService service = new CustomUserDetailsService(userRepository);

        User u1 = userWithOrg("org-1");
        User u2 = userWithOrg("org-2");
        when(userRepository.findAllByEmailIgnoreCase("shared@example.com")).thenReturn(List.of(u1, u2));

        assertThatThrownBy(() -> service.loadUserByUsername("shared@example.com"))
                .isInstanceOf(UsernameNotFoundException.class)
                .hasMessageContaining("Ambiguous email");
    }

    private User userWithOrg(String slug) {
        Organization org = new Organization();
        org.setId(UUID.randomUUID());
        org.setName(slug);
        org.setSlug(slug);
        org.setActive(true);

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setOrganization(org);
        user.setEmail("shared@example.com");
        user.setFullName("Shared User");
        user.setPasswordHash("hashed");
        user.setStatus("ACTIVE");
        return user;
    }
}
