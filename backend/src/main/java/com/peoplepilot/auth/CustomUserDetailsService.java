package com.peoplepilot.auth;

import com.peoplepilot.user.User;
import com.peoplepilot.user.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        List<User> users = userRepository.findAllByEmailIgnoreCase(username);
        if (users.isEmpty()) {
            throw new UsernameNotFoundException("User not found");
        }
        if (users.size() > 1) {
            throw new UsernameNotFoundException("Ambiguous email across multiple organizations; organizationSlug is required");
        }
        return new CustomUserDetails(users.get(0));
    }

    public CustomUserDetails loadByIdAndOrganization(UUID userId, UUID orgId) {
        User user = userRepository.findByIdAndOrganizationId(userId, orgId)
                .orElseThrow(() -> new UsernameNotFoundException("User not found in organization"));
        return new CustomUserDetails(user);
    }
}
