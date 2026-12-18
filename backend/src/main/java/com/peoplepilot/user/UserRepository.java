package com.peoplepilot.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("SELECT u FROM User u JOIN FETCH u.organization LEFT JOIN FETCH u.roles WHERE LOWER(u.email) = LOWER(:email) AND u.organization.slug = :orgSlug")
    Optional<User> findByEmailAndOrgSlug(@Param("email") String email, @Param("orgSlug") String orgSlug);

    @Query("SELECT u FROM User u JOIN FETCH u.organization LEFT JOIN FETCH u.roles WHERE LOWER(u.email) = LOWER(:email)")
    List<User> findAllByEmailIgnoreCase(@Param("email") String email);

    @Query("SELECT u FROM User u JOIN FETCH u.organization LEFT JOIN FETCH u.roles WHERE u.id = :id AND u.organization.id = :orgId")
    Optional<User> findByIdAndOrganizationId(@Param("id") UUID id, @Param("orgId") UUID orgId);

    boolean existsByOrganizationIdAndEmailIgnoreCase(UUID organizationId, String email);

    List<User> findByOrganizationIdOrderByFullNameAsc(UUID organizationId);
}
