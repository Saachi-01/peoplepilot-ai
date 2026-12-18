package com.peoplepilot.approvals;

import com.peoplepilot.approvals.dto.ApprovalDecisionRequest;
import com.peoplepilot.approvals.dto.ApprovalDto;
import com.peoplepilot.approvals.dto.CreateApprovalRequest;
import com.peoplepilot.audit.AuditService;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ApiException;
import com.peoplepilot.common.exception.ConflictException;
import com.peoplepilot.common.exception.ForbiddenException;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.integrations.ItTicket;
import com.peoplepilot.integrations.ItTicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class ApprovalService {

    private static final Set<String> HR_APPROVERS = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_HR_MANAGER");
    private static final Set<String> IT_OR_HR_APPROVERS = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_IT_ADMIN");

    private final ApprovalRepository approvalRepository;
    private final ItTicketRepository itTicketRepository;
    private final AuditService auditService;
    private final JdbcTemplate jdbcTemplate;

    public ApprovalService(
            ApprovalRepository approvalRepository,
            ItTicketRepository itTicketRepository,
            AuditService auditService,
            JdbcTemplate jdbcTemplate
    ) {
        this.approvalRepository = approvalRepository;
        this.itTicketRepository = itTicketRepository;
        this.auditService = auditService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public List<ApprovalDto> listApprovals(CustomUserDetails caller, ApprovalStatus status) {
        UUID orgId = TenantContext.requireOrganizationId();
        List<Approval> approvals = status != null
                ? approvalRepository.findByOrganizationIdAndStatusOrderByRequestedAtDesc(orgId, status)
                : approvalRepository.findByOrganizationIdOrderByRequestedAtDesc(orgId);

        boolean isHrOrSuper = hasAnyRole(caller, HR_APPROVERS);
        boolean isItAdmin = hasRole(caller, "ROLE_IT_ADMIN");

        return approvals.stream()
                .filter(a -> isHrOrSuper
                        || (isItAdmin && a.getActionType() == ApprovalActionType.OFFBOARDING_ACCOUNT_DEACTIVATION)
                        || a.getRequestedBy().equals(caller.getUserId()))
                .map(ApprovalDto::from)
                .toList();
    }

    @Transactional
    public ApprovalDto createRequest(CustomUserDetails caller, CreateApprovalRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        Approval saved = createPendingApproval(
                orgId,
                caller.getUserId(),
                request.actionType(),
                request.targetEntityType().trim().toUpperCase(),
                request.targetEntityId(),
                request.workflowType(),
                request.workflowId(),
                request.reason().trim(),
                request.payloadJson()
        );
        return ApprovalDto.from(saved);
    }

    @Transactional
    public Approval createPendingApproval(
            UUID orgId,
            UUID requestedBy,
            ApprovalActionType actionType,
            String targetEntityType,
            UUID targetEntityId,
            String workflowType,
            UUID workflowId,
            String reason,
            String payloadJson
    ) {
        Approval approval = new Approval();
        approval.setOrganizationId(orgId);
        approval.setActionType(actionType);
        approval.setTargetEntityType(targetEntityType);
        approval.setTargetEntityId(targetEntityId);
        approval.setWorkflowType(workflowType);
        approval.setWorkflowId(workflowId);
        approval.setStatus(ApprovalStatus.PENDING);
        approval.setRequestedBy(requestedBy);
        approval.setReason(reason);
        approval.setPayloadJson(payloadJson);
        approval.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));

        approval = approvalRepository.saveAndFlush(approval);

        auditService.record(
                orgId,
                requestedBy,
                "APPROVAL_REQUESTED",
                "APPROVAL",
                approval.getId(),
                Map.of("actionType", actionType.name(), "targetEntityId", targetEntityId.toString())
        );

        return approval;
    }

    @Transactional
    public ApprovalDto decide(
            CustomUserDetails caller,
            UUID approvalId,
            ApprovalStatus decision,
            ApprovalDecisionRequest request
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        Approval approval = approvalRepository.findByIdAndOrganizationId(approvalId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Approval request not found"));

        if (!Objects.equals(approval.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(Approval.class, approvalId);
        }

        if (approval.getStatus() != ApprovalStatus.PENDING) {
            throw new ConflictException("Approval is already in terminal status: " + approval.getStatus());
        }

        if (approval.getExpiresAt() != null && approval.getExpiresAt().isBefore(Instant.now())) {
            approval.setStatus(ApprovalStatus.EXPIRED);
            approvalRepository.saveAndFlush(approval);
            throw new ConflictException("Approval request has expired");
        }

        enforceApproverAuthority(caller, approval.getActionType());

        String notes = request.decisionNotes() != null ? request.decisionNotes().trim() : "";
        if (decision == ApprovalStatus.REJECTED && notes.isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "REJECTION_REASON_REQUIRED",
                    "A rejection reason is required when rejecting an approval request"
            );
        }

        approval.setStatus(decision);
        approval.setApprovingUserId(caller.getUserId());
        approval.setDecidedAt(Instant.now());
        approval.setDecisionNotes(notes.isEmpty() ? null : notes);

        if (decision == ApprovalStatus.APPROVED && approval.getActionType() == ApprovalActionType.OFFBOARDING_ACCOUNT_DEACTIVATION
                && approval.getWorkflowId() != null) {
            List<ItTicket> tickets = itTicketRepository.findByOrganizationIdAndWorkflowId(orgId, approval.getWorkflowId());
            int updatedCount = 0;
            for (ItTicket ticket : tickets) {
                if ("ACCOUNT_DEACTIVATION".equals(ticket.getTicketType())) {
                    ticket.setStatus("APPROVED_FOR_DEACTIVATION");
                    ticket.setApprovalId(approval.getId());
                    itTicketRepository.save(ticket);
                    updatedCount++;
                }
            }
            approval.setExecutionResultJson("{\"deactivationTicketsAuthorized\":" + updatedCount + "}");
        } else {
            approval.setExecutionResultJson("{\"decision\":\"" + decision.name() + "\"}");
        }

        approval = approvalRepository.saveAndFlush(approval);

        auditService.record(
                orgId,
                caller.getUserId(),
                decision == ApprovalStatus.APPROVED ? "APPROVAL_APPROVED" : "APPROVAL_REJECTED",
                "APPROVAL",
                approval.getId(),
                Map.of("actionType", approval.getActionType().name(), "targetEntityId", approval.getTargetEntityId().toString())
        );

        jdbcTemplate.update(
                "INSERT INTO notifications (id, organization_id, recipient_user_id, title, message, severity, is_read, link_url, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, FALSE, '/approvals', ?)",
                UUID.randomUUID(),
                orgId,
                approval.getRequestedBy(),
                "Approval " + (decision == ApprovalStatus.APPROVED ? "Approved" : "Rejected"),
                approval.getActionType().name() + ": " + (approval.getDecisionNotes() != null ? approval.getDecisionNotes() : approval.getReason()),
                decision == ApprovalStatus.APPROVED ? "INFO" : "WARNING",
                Timestamp.from(Instant.now())
        );

        return ApprovalDto.from(approval);
    }

    public Approval requireApprovedForTarget(UUID orgId, ApprovalActionType actionType, UUID targetEntityId, String message) {
        return approvalRepository
                .findFirstByOrganizationIdAndActionTypeAndTargetEntityIdAndStatusOrderByDecidedAtDesc(
                        orgId, actionType, targetEntityId, ApprovalStatus.APPROVED
                )
                .orElseThrow(() -> new ForbiddenException(message));
    }

    public void requireApprovedForWorkflow(UUID orgId, UUID workflowId, ApprovalActionType actionType, String message) {
        boolean approved = approvalRepository.existsByOrganizationIdAndWorkflowIdAndActionTypeAndStatus(
                orgId, workflowId, actionType, ApprovalStatus.APPROVED
        );
        if (!approved) {
            throw new ForbiddenException(message);
        }
    }

    private void enforceApproverAuthority(CustomUserDetails caller, ApprovalActionType actionType) {
        boolean allowed = switch (actionType) {
            case OFFBOARDING_ACCOUNT_DEACTIVATION -> hasAnyRole(caller, IT_OR_HR_APPROVERS);
            case OFFBOARDING_FINAL_CLEARANCE, DOCUMENT_STATUS_OVERRIDE, EMPLOYEE_STATUS_OVERRIDE, EXTERNAL_EMAIL_SEND ->
                    hasAnyRole(caller, HR_APPROVERS);
        };
        if (!allowed) {
            throw new ForbiddenException("Your role is not authorized to decide " + actionType + " approvals");
        }
    }

    private boolean hasRole(CustomUserDetails caller, String role) {
        return caller.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(role));
    }

    private boolean hasAnyRole(CustomUserDetails caller, Set<String> roles) {
        return caller.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }
}
