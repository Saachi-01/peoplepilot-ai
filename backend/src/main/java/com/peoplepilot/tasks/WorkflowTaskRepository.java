package com.peoplepilot.tasks;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkflowTaskRepository extends JpaRepository<WorkflowTask, UUID> {

    @Query("""
            SELECT t FROM WorkflowTask t
            LEFT JOIN FETCH t.employee e
            LEFT JOIN FETCH e.user
            LEFT JOIN FETCH e.reportingManager rm
            LEFT JOIN FETCH rm.user
            WHERE t.id = :id AND t.organizationId = :orgId
            """)
    Optional<WorkflowTask> findByIdAndOrganizationId(@Param("id") UUID id, @Param("orgId") UUID orgId);

    @Query("""
            SELECT t FROM WorkflowTask t
            LEFT JOIN FETCH t.employee
            WHERE t.organizationId = :orgId
              AND (:workflowType IS NULL OR t.workflowType = :workflowType)
              AND (:workflowId IS NULL OR t.workflowId = :workflowId)
              AND (:status IS NULL OR t.status = :status)
            ORDER BY t.dueDate ASC, t.createdAt DESC
            """)
    List<WorkflowTask> findFiltered(
            @Param("orgId") UUID orgId,
            @Param("workflowType") WorkflowType workflowType,
            @Param("workflowId") UUID workflowId,
            @Param("status") TaskStatus status
    );

    List<WorkflowTask> findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
            UUID organizationId,
            WorkflowType workflowType,
            UUID workflowId
    );

    long countByOrganizationIdAndStatusNotInAndDueDateBefore(
            UUID organizationId,
            List<TaskStatus> terminalStatuses,
            LocalDate today
    );
}
