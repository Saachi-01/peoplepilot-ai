package com.peoplepilot.approvals;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApprovalRepository extends JpaRepository<Approval, UUID> {

    Optional<Approval> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<Approval> findByOrganizationIdAndStatusOrderByRequestedAtDesc(UUID organizationId, ApprovalStatus status);

    List<Approval> findByOrganizationIdOrderByRequestedAtDesc(UUID organizationId);

    long countByOrganizationIdAndStatus(UUID organizationId, ApprovalStatus status);

    boolean existsByOrganizationIdAndActionTypeAndTargetEntityIdAndStatus(
            UUID organizationId,
            ApprovalActionType actionType,
            UUID targetEntityId,
            ApprovalStatus status
    );

    Optional<Approval> findFirstByOrganizationIdAndActionTypeAndTargetEntityIdAndStatusOrderByDecidedAtDesc(
            UUID organizationId,
            ApprovalActionType actionType,
            UUID targetEntityId,
            ApprovalStatus status
    );

    boolean existsByOrganizationIdAndWorkflowIdAndActionTypeAndStatus(
            UUID organizationId,
            UUID workflowId,
            ApprovalActionType actionType,
            ApprovalStatus status
    );
}
