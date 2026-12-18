package com.peoplepilot.onboarding;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OnboardingWorkflowRepository extends JpaRepository<OnboardingWorkflow, UUID> {

    @Query("""
            SELECT w FROM OnboardingWorkflow w
            JOIN FETCH w.employee e
            LEFT JOIN FETCH e.department
            LEFT JOIN FETCH e.user
            LEFT JOIN FETCH e.reportingManager rm
            LEFT JOIN FETCH rm.user
            WHERE w.id = :id AND w.organizationId = :orgId
            """)
    Optional<OnboardingWorkflow> findByIdAndOrganizationId(@Param("id") UUID id, @Param("orgId") UUID orgId);

    @Query("""
            SELECT w FROM OnboardingWorkflow w
            JOIN FETCH w.employee e
            LEFT JOIN FETCH e.department
            WHERE w.organizationId = :orgId
            ORDER BY w.createdAt DESC
            """)
    List<OnboardingWorkflow> findAllByOrganizationId(@Param("orgId") UUID orgId);

    @Query("""
            SELECT w FROM OnboardingWorkflow w
            JOIN FETCH w.employee e
            LEFT JOIN FETCH e.department
            LEFT JOIN e.reportingManager rm
            LEFT JOIN rm.user rmu
            LEFT JOIN e.user eu
            WHERE w.organizationId = :orgId
              AND (rmu.id = :managerUserId OR eu.id = :managerUserId)
            ORDER BY w.createdAt DESC
            """)
    List<OnboardingWorkflow> findByManagerTeam(@Param("orgId") UUID orgId, @Param("managerUserId") UUID managerUserId);

    @Query("""
            SELECT w FROM OnboardingWorkflow w
            JOIN FETCH w.employee e
            LEFT JOIN FETCH e.department
            WHERE w.organizationId = :orgId AND e.user.id = :userId
            ORDER BY w.createdAt DESC
            """)
    List<OnboardingWorkflow> findBySelfUser(@Param("orgId") UUID orgId, @Param("userId") UUID userId);

    boolean existsByOrganizationIdAndEmployeeIdAndStatusNotIn(
            UUID organizationId,
            UUID employeeId,
            List<OnboardingStatus> terminalStatuses
    );
}
