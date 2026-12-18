package com.peoplepilot.employee;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {

    @Query("""
            SELECT e FROM Employee e
            LEFT JOIN FETCH e.department
            LEFT JOIN FETCH e.reportingManager rm
            LEFT JOIN FETCH rm.user
            LEFT JOIN FETCH e.user
            WHERE e.id = :id AND e.organization.id = :orgId
            """)
    Optional<Employee> findByIdAndOrganizationId(@Param("id") UUID id, @Param("orgId") UUID orgId);

    Optional<Employee> findByUserIdAndOrganizationId(UUID userId, UUID orgId);

    Optional<Employee> findByOrganizationIdAndEmployeeCodeIgnoreCase(UUID organizationId, String employeeCode);

    boolean existsByOrganizationIdAndEmployeeCodeIgnoreCase(UUID organizationId, String employeeCode);

    boolean existsByOrganizationIdAndEmailIgnoreCase(UUID organizationId, String email);

    long countByOrganizationId(UUID organizationId);

    long countByOrganizationIdAndDepartmentId(UUID organizationId, UUID departmentId);

    long countByOrganizationIdAndLifecycleStatus(UUID organizationId, EmployeeLifecycleStatus status);

    @Query("""
            SELECT e FROM Employee e
            LEFT JOIN e.department d
            WHERE e.organization.id = :orgId
              AND (:departmentId IS NULL OR d.id = :departmentId)
              AND (:status IS NULL OR e.lifecycleStatus = :status)
              AND (:search IS NULL OR :search = ''
                   OR LOWER(e.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(e.email) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(e.employeeCode) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(e.designation) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY e.createdAt DESC
            """)
    Page<Employee> searchEmployees(
            @Param("orgId") UUID orgId,
            @Param("search") String search,
            @Param("departmentId") UUID departmentId,
            @Param("status") EmployeeLifecycleStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT COALESCE(d.name, 'Unassigned'), COUNT(e)
            FROM Employee e
            LEFT JOIN e.department d
            WHERE e.organization.id = :orgId
            GROUP BY d.name
            ORDER BY COUNT(e) DESC
            """)
    List<Object[]> countByDepartment(@Param("orgId") UUID orgId);

    @Query("""
            SELECT e.lifecycleStatus, COUNT(e)
            FROM Employee e
            WHERE e.organization.id = :orgId
            GROUP BY e.lifecycleStatus
            """)
    List<Object[]> countByLifecycleStatus(@Param("orgId") UUID orgId);

    List<Employee> findTop5ByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);

    @Query("""
            SELECT e FROM Employee e
            LEFT JOIN e.department d
            LEFT JOIN e.reportingManager rm
            LEFT JOIN rm.user rmu
            LEFT JOIN e.user eu
            WHERE e.organization.id = :orgId
              AND (rmu.id = :managerUserId OR eu.id = :managerUserId)
              AND (:departmentId IS NULL OR d.id = :departmentId)
              AND (:status IS NULL OR e.lifecycleStatus = :status)
              AND (:search IS NULL OR :search = ''
                   OR LOWER(e.fullName) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(e.email) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(e.employeeCode) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(e.designation) LIKE LOWER(CONCAT('%', :search, '%')))
            ORDER BY e.createdAt DESC
            """)
    Page<Employee> searchDirectReports(
            @Param("orgId") UUID orgId,
            @Param("managerUserId") UUID managerUserId,
            @Param("search") String search,
            @Param("departmentId") UUID departmentId,
            @Param("status") EmployeeLifecycleStatus status,
            Pageable pageable
    );

    @Query("""
            SELECT COUNT(e) FROM Employee e
            LEFT JOIN e.reportingManager rm
            LEFT JOIN rm.user rmu
            LEFT JOIN e.user eu
            WHERE e.organization.id = :orgId
              AND (rmu.id = :managerUserId OR eu.id = :managerUserId)
            """)
    long countDirectReports(@Param("orgId") UUID orgId, @Param("managerUserId") UUID managerUserId);

    @Query("""
            SELECT COUNT(e) FROM Employee e
            LEFT JOIN e.reportingManager rm
            LEFT JOIN rm.user rmu
            LEFT JOIN e.user eu
            WHERE e.organization.id = :orgId
              AND (rmu.id = :managerUserId OR eu.id = :managerUserId)
              AND e.lifecycleStatus = :status
            """)
    long countDirectReportsByStatus(
            @Param("orgId") UUID orgId,
            @Param("managerUserId") UUID managerUserId,
            @Param("status") EmployeeLifecycleStatus status
    );

    @Query("""
            SELECT COALESCE(d.name, 'Unassigned'), COUNT(e)
            FROM Employee e
            LEFT JOIN e.department d
            LEFT JOIN e.reportingManager rm
            LEFT JOIN rm.user rmu
            LEFT JOIN e.user eu
            WHERE e.organization.id = :orgId
              AND (rmu.id = :managerUserId OR eu.id = :managerUserId)
            GROUP BY d.name
            ORDER BY COUNT(e) DESC
            """)
    List<Object[]> countDirectReportsByDepartment(@Param("orgId") UUID orgId, @Param("managerUserId") UUID managerUserId);

    @Query("""
            SELECT e.lifecycleStatus, COUNT(e)
            FROM Employee e
            LEFT JOIN e.reportingManager rm
            LEFT JOIN rm.user rmu
            LEFT JOIN e.user eu
            WHERE e.organization.id = :orgId
              AND (rmu.id = :managerUserId OR eu.id = :managerUserId)
            GROUP BY e.lifecycleStatus
            """)
    List<Object[]> countDirectReportsByLifecycleStatus(@Param("orgId") UUID orgId, @Param("managerUserId") UUID managerUserId);

    @Query("""
            SELECT e FROM Employee e
            LEFT JOIN FETCH e.department
            LEFT JOIN e.reportingManager rm
            LEFT JOIN rm.user rmu
            LEFT JOIN e.user eu
            WHERE e.organization.id = :orgId
              AND (rmu.id = :managerUserId OR eu.id = :managerUserId)
            ORDER BY e.createdAt DESC
            """)
    List<Employee> findDirectReportsTop(@Param("orgId") UUID orgId, @Param("managerUserId") UUID managerUserId, Pageable pageable);
}
