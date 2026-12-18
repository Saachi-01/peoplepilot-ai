package com.peoplepilot.tasks;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface TaskAssignmentRepository extends JpaRepository<TaskAssignment, UUID> {
    List<TaskAssignment> findByOrganizationIdAndTaskId(UUID organizationId, UUID taskId);
    boolean existsByOrganizationIdAndTaskIdAndAssigneeUserId(UUID organizationId, UUID taskId, UUID assigneeUserId);
}
