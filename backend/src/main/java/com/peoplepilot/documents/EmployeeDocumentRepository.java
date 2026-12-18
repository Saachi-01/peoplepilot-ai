package com.peoplepilot.documents;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeDocumentRepository extends JpaRepository<EmployeeDocument, UUID> {

    @Query("""
            SELECT d FROM EmployeeDocument d
            JOIN FETCH d.employee e
            LEFT JOIN FETCH e.user
            LEFT JOIN FETCH e.reportingManager rm
            LEFT JOIN FETCH rm.user
            WHERE d.id = :id AND d.organizationId = :orgId
            """)
    Optional<EmployeeDocument> findByIdAndOrganizationId(@Param("id") UUID id, @Param("orgId") UUID orgId);

    @Query("""
            SELECT d FROM EmployeeDocument d
            JOIN FETCH d.employee e
            WHERE d.organizationId = :orgId AND e.id = :employeeId
            ORDER BY d.createdAt DESC
            """)
    List<EmployeeDocument> findByOrgAndEmployee(@Param("orgId") UUID orgId, @Param("employeeId") UUID employeeId);

    @Query("""
            SELECT d FROM EmployeeDocument d
            JOIN FETCH d.employee e
            WHERE d.organizationId = :orgId
            ORDER BY d.createdAt DESC
            """)
    List<EmployeeDocument> findAllByOrganizationId(@Param("orgId") UUID orgId);

    @Query("""
            SELECT d FROM EmployeeDocument d
            JOIN FETCH d.employee e
            LEFT JOIN e.reportingManager rm
            LEFT JOIN rm.user rmu
            LEFT JOIN e.user eu
            WHERE d.organizationId = :orgId
              AND (rmu.id = :managerUserId OR eu.id = :managerUserId)
            ORDER BY d.createdAt DESC
            """)
    List<EmployeeDocument> findByManagerTeam(@Param("orgId") UUID orgId, @Param("managerUserId") UUID managerUserId);

    @Query("""
            SELECT d FROM EmployeeDocument d
            JOIN FETCH d.employee e
            WHERE d.organizationId = :orgId AND e.user.id = :userId
            ORDER BY d.createdAt DESC
            """)
    List<EmployeeDocument> findBySelfUser(@Param("orgId") UUID orgId, @Param("userId") UUID userId);
}
