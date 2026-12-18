package com.peoplepilot.config;

import com.peoplepilot.ai.memory.ChatMessage;
import com.peoplepilot.ai.memory.ChatMessageRepository;
import com.peoplepilot.ai.memory.ChatSession;
import com.peoplepilot.ai.memory.ChatSessionRepository;
import com.peoplepilot.ai.orchestrator.*;
import com.peoplepilot.approvals.*;
import com.peoplepilot.audit.AuditLog;
import com.peoplepilot.audit.AuditLogRepository;
import com.peoplepilot.documents.*;
import com.peoplepilot.employee.Employee;
import com.peoplepilot.integrations.*;
import com.peoplepilot.offboarding.OffboardingStatus;
import com.peoplepilot.offboarding.OffboardingWorkflow;
import com.peoplepilot.offboarding.OffboardingWorkflowRepository;
import com.peoplepilot.onboarding.OnboardingStatus;
import com.peoplepilot.onboarding.OnboardingWorkflow;
import com.peoplepilot.onboarding.OnboardingWorkflowRepository;
import com.peoplepilot.tasks.*;
import com.peoplepilot.user.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Modular helper for idempotently seeding workflow, approval, IT/asset, communication,
 * and AI observability [DEMO] edge-cases across all database tables.
 */
@Component
class DemoDatasetHelper {

    private final OnboardingWorkflowRepository onboardingRepository;
    private final OffboardingWorkflowRepository offboardingRepository;
    private final WorkflowTaskRepository taskRepository;
    private final TaskAssignmentRepository taskAssignmentRepository;
    private final ApprovalRepository approvalRepository;
    private final EmployeeDocumentRepository documentRepository;
    private final DocumentStorageProvider storageProvider;
    private final ItTicketRepository itTicketRepository;
    private final EmailLogRepository emailLogRepository;
    private final AgentExecutionRepository agentExecutionRepository;
    private final AgentToolCallRepository agentToolCallRepository;
    private final ChatSessionRepository chatSessionRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final AuditLogRepository auditLogRepository;
    private final JdbcTemplate jdbcTemplate;

    DemoDatasetHelper(
            OnboardingWorkflowRepository onboardingRepository,
            OffboardingWorkflowRepository offboardingRepository,
            WorkflowTaskRepository taskRepository,
            TaskAssignmentRepository taskAssignmentRepository,
            ApprovalRepository approvalRepository,
            EmployeeDocumentRepository documentRepository,
            DocumentStorageProvider storageProvider,
            ItTicketRepository itTicketRepository,
            EmailLogRepository emailLogRepository,
            AgentExecutionRepository agentExecutionRepository,
            AgentToolCallRepository agentToolCallRepository,
            ChatSessionRepository chatSessionRepository,
            ChatMessageRepository chatMessageRepository,
            AuditLogRepository auditLogRepository,
            JdbcTemplate jdbcTemplate
    ) {
        this.onboardingRepository = onboardingRepository;
        this.offboardingRepository = offboardingRepository;
        this.taskRepository = taskRepository;
        this.taskAssignmentRepository = taskAssignmentRepository;
        this.approvalRepository = approvalRepository;
        this.documentRepository = documentRepository;
        this.storageProvider = storageProvider;
        this.itTicketRepository = itTicketRepository;
        this.emailLogRepository = emailLogRepository;
        this.agentExecutionRepository = agentExecutionRepository;
        this.agentToolCallRepository = agentToolCallRepository;
        this.chatSessionRepository = chatSessionRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.auditLogRepository = auditLogRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    record OnboardingSeedSpec(Employee employee, OnboardingStatus status, int progress, int joiningOffsetDays, boolean cancelled) {}

    void seedOnboardingCatalog(
            UUID orgId,
            User hrAdmin,
            User hrManager,
            User itAdmin,
            User engManager,
            Map<String, Employee> employees
    ) {
        Map<UUID, OnboardingWorkflow> existingByEmp = new HashMap<>();
        for (OnboardingWorkflow wf : onboardingRepository.findAllByOrganizationId(orgId)) {
            existingByEmp.putIfAbsent(wf.getEmployee().getId(), wf);
        }

        List<OnboardingSeedSpec> specs = List.of(
                new OnboardingSeedSpec(employees.get("EMP-105"), OnboardingStatus.DRAFT, 0, 14, false),
                new OnboardingSeedSpec(employees.get("EMP-112"), OnboardingStatus.INITIATED, 15, 10, false),
                new OnboardingSeedSpec(employees.get("EMP-106"), OnboardingStatus.IN_PROGRESS, 50, 5, false),
                new OnboardingSeedSpec(employees.get("EMP-108"), OnboardingStatus.AWAITING_DOCUMENTS, 25, 3, false),
                new OnboardingSeedSpec(employees.get("EMP-113"), OnboardingStatus.AWAITING_APPROVAL, 60, 4, false),
                new OnboardingSeedSpec(employees.get("EMP-114"), OnboardingStatus.AWAITING_IT_SETUP, 70, 2, false),
                new OnboardingSeedSpec(employees.get("EMP-115"), OnboardingStatus.READY_FOR_JOINING, 95, 1, false),
                new OnboardingSeedSpec(employees.get("EMP-109"), OnboardingStatus.COMPLETED, 100, -21, false),
                new OnboardingSeedSpec(employees.get("EMP-116"), OnboardingStatus.CANCELLED, 20, -2, true),
                new OnboardingSeedSpec(employees.get("EMP-123"), OnboardingStatus.FAILED, 10, 1, false)
        );

        for (OnboardingSeedSpec spec : specs) {
            if (spec.employee() == null || existingByEmp.containsKey(spec.employee().getId())) {
                continue;
            }
            OnboardingWorkflow wf = new OnboardingWorkflow();
            wf.setOrganizationId(orgId);
            wf.setEmployee(spec.employee());
            wf.setStatus(spec.status());
            wf.setInitiatedBy(hrAdmin.getId());
            wf.setTargetJoiningDate(LocalDate.now().plusDays(spec.joiningOffsetDays()));
            wf.setProgressPercent(spec.progress());
            wf.setMandatoryTaskConfigJson("{\"demo\":true,\"mandatoryCategories\":[\"DOCUMENT\",\"IT\",\"HR\"]}");
            if (spec.status() != OnboardingStatus.DRAFT) {
                wf.setStartedAt(Instant.now().minus(3, ChronoUnit.DAYS));
            }
            if (spec.status() == OnboardingStatus.COMPLETED || spec.cancelled()) {
                wf.setCompletedAt(Instant.now().minus(1, ChronoUnit.DAYS));
            }
            wf = onboardingRepository.save(wf);
            seedTasksForOnboarding(orgId, wf, hrAdmin, hrManager, itAdmin, engManager);
        }

        // Guarantee at least one overdue onboarding task on active workflow EMP-106
        OnboardingWorkflow emp106Wf = existingByEmp.get(employees.get("EMP-106").getId());
        if (emp106Wf != null) {
            List<WorkflowTask> existing106Tasks = taskRepository.findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
                    orgId, WorkflowType.ONBOARDING, emp106Wf.getId());
            boolean hasOverdue = existing106Tasks.stream()
                    .anyMatch(t -> t.getStatus() != TaskStatus.COMPLETED && t.getDueDate() != null && t.getDueDate().isBefore(LocalDate.now()));
            if (!hasOverdue) {
                createTask(orgId, WorkflowType.ONBOARDING, emp106Wf.getId(), employees.get("EMP-106"),
                        "[DEMO] Collect Missing PAN Card Scan (Overdue)",
                        "Overdue onboarding document follow-up for Siddharth Joshi",
                        TaskCategory.DOCUMENT, true, TaskStatus.PENDING, LocalDate.now().minusDays(2),
                        hrManager.getId(), "HR_MANAGER", hrAdmin.getId());
            }
        }
    }

    private void seedTasksForOnboarding(
            UUID orgId,
            OnboardingWorkflow wf,
            User hrAdmin,
            User hrManager,
            User itAdmin,
            User engManager
    ) {
        Employee emp = wf.getEmployee();
        switch (wf.getStatus()) {
            case INITIATED -> {
                createTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                        "[DEMO] Send Pre-Boarding Welcome Guide", "Trigger Day-0 welcome communication",
                        TaskCategory.COMMUNICATION, true, TaskStatus.IN_PROGRESS, LocalDate.now().plusDays(1),
                        hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
                createTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                        "[DEMO] Assign Buddy & Week-1 Plan", "Assign engineering mentor",
                        TaskCategory.MANAGER, false, TaskStatus.PENDING, LocalDate.now().plusDays(5),
                        engManager.getId(), "MANAGER", hrAdmin.getId());
            }
            case AWAITING_APPROVAL -> {
                createTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                        "[DEMO] Review Alternate Address Proof Override", "Requires HR_ADMIN document override approval",
                        TaskCategory.DOCUMENT, true, TaskStatus.IN_PROGRESS, LocalDate.now().plusDays(1),
                        hrManager.getId(), "HR_MANAGER", hrAdmin.getId());
            }
            case AWAITING_IT_SETUP -> {
                createTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                        "[DEMO] Complete Okta MFA & VPN Provisioning", "Finalize developer VPN & GitHub seats",
                        TaskCategory.IT, true, TaskStatus.IN_PROGRESS, LocalDate.now().minusDays(1),
                        itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
            }
            case READY_FOR_JOINING -> {
                createTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                        "[DEMO] Finalize Day-1 Welcome Desk", "Security badge & desk ready for joining",
                        TaskCategory.HR, true, TaskStatus.COMPLETED, LocalDate.now(),
                        hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
            }
            case CANCELLED -> {
                createTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                        "[DEMO] Close Rescinded Offer & Cancel IT Queue", "Cancelled prior to joining date",
                        TaskCategory.HR, true, TaskStatus.CANCELLED, LocalDate.now().minusDays(1),
                        hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
            }
            case FAILED -> {
                createTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                        "[DEMO] Supply Missing Department, Phone & Manager Info", "Failed validation due to incomplete pre-hire metadata",
                        TaskCategory.HR, true, TaskStatus.PENDING, LocalDate.now().minusDays(1),
                        hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
            }
            default -> {
                // Handled by initial seed or completed state
            }
        }
    }

    record OffboardingSeedSpec(
            Employee employee,
            OffboardingStatus status,
            int progress,
            boolean mgr,
            boolean asset,
            boolean it,
            boolean hr,
            int lwdOffsetDays
    ) {}

    void seedOffboardingCatalog(
            UUID orgId,
            User superAdmin,
            User hrAdmin,
            User itAdmin,
            User engManager,
            Employee mgrEmp,
            Map<String, Employee> employees
    ) {
        Map<UUID, OffboardingWorkflow> existingByEmp = new HashMap<>();
        for (OffboardingWorkflow wf : offboardingRepository.findAllByOrganizationId(orgId)) {
            existingByEmp.putIfAbsent(wf.getEmployee().getId(), wf);
        }

        List<OffboardingSeedSpec> specs = List.of(
                new OffboardingSeedSpec(employees.get("EMP-117"), OffboardingStatus.INITIATED, 10, false, false, false, false, 18),
                new OffboardingSeedSpec(employees.get("EMP-125"), OffboardingStatus.IN_PROGRESS, 20, false, false, false, false, 14),
                new OffboardingSeedSpec(employees.get("EMP-118"), OffboardingStatus.MANAGER_CLEARANCE, 25, false, false, false, false, 10),
                new OffboardingSeedSpec(employees.get("EMP-119"), OffboardingStatus.ASSET_RETURN_PENDING, 45, true, false, false, false, 6),
                new OffboardingSeedSpec(employees.get("EMP-107"), OffboardingStatus.IT_CLEARANCE_PENDING, 55, true, true, false, false, 4),
                new OffboardingSeedSpec(employees.get("EMP-120"), OffboardingStatus.HR_CLEARANCE_PENDING, 80, true, true, true, false, 2),
                new OffboardingSeedSpec(employees.get("EMP-121"), OffboardingStatus.AWAITING_FINAL_APPROVAL, 90, true, true, true, false, 1),
                new OffboardingSeedSpec(employees.get("EMP-110"), OffboardingStatus.COMPLETED, 100, true, true, true, true, -15),
                new OffboardingSeedSpec(employees.get("EMP-126"), OffboardingStatus.CANCELLED, 15, false, false, false, false, 10)
        );

        for (OffboardingSeedSpec spec : specs) {
            if (spec.employee() == null || existingByEmp.containsKey(spec.employee().getId())) {
                continue;
            }
            OffboardingWorkflow wf = new OffboardingWorkflow();
            wf.setOrganizationId(orgId);
            wf.setEmployee(spec.employee());
            wf.setStatus(spec.status());
            wf.setExitType("RESIGNATION");
            wf.setExitReason("[DEMO] Sample exit workflow state: " + spec.status().name());
            wf.setResignationDate(LocalDate.now().minusDays(20));
            wf.setLastWorkingDay(LocalDate.now().plusDays(spec.lwdOffsetDays()));
            wf.setReportingManagerId(mgrEmp.getId());
            wf.setInitiatedBy(hrAdmin.getId());
            wf.setProgressPercent(spec.progress());
            wf.setManagerCleared(spec.mgr());
            wf.setAssetReturned(spec.asset());
            wf.setItCleared(spec.it());
            wf.setHrCleared(spec.hr());
            wf.setStartedAt(Instant.now().minus(5, ChronoUnit.DAYS));
            if (spec.status() == OffboardingStatus.COMPLETED || spec.status() == OffboardingStatus.CANCELLED) {
                wf.setCompletedAt(Instant.now().minus(15, ChronoUnit.DAYS));
            }
            wf = offboardingRepository.save(wf);
            existingByEmp.put(spec.employee().getId(), wf);

            if (spec.status() == OffboardingStatus.ASSET_RETURN_PENDING) {
                createTask(orgId, WorkflowType.OFFBOARDING, wf.getId(), spec.employee(),
                        "[DEMO] Ship Back Corporate MacBook Pro & Monitor", "Awaiting courier pickup confirmation",
                        TaskCategory.IT, true, TaskStatus.IN_PROGRESS, LocalDate.now().minusDays(1),
                        itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
            } else if (spec.status() == OffboardingStatus.MANAGER_CLEARANCE) {
                createTask(orgId, WorkflowType.OFFBOARDING, wf.getId(), spec.employee(),
                        "[DEMO] Sign Off Codebase Handover Checklist", "Manager clearance pending",
                        TaskCategory.MANAGER, true, TaskStatus.PENDING, LocalDate.now().plusDays(2),
                        engManager.getId(), "MANAGER", hrAdmin.getId());
            }
        }
    }

    void seedDocumentsCatalog(UUID orgId, User hrAdmin, User hrManager, Map<String, Employee> employees) {
        List<EmployeeDocument> existing = documentRepository.findAllByOrganizationId(orgId);
        Set<String> existingKeys = new HashSet<>();
        for (EmployeeDocument d : existing) {
            existingKeys.add(d.getEmployee().getId() + ":" + d.getDocumentType() + ":" + d.getStatus());
        }

        // EMP-114 REJECTED scan (unreadable image/PDF edge case, no automated rejection without human review)
        Employee emp114 = employees.get("EMP-114");
        if (emp114 != null && existingKeys.stream().noneMatch(k -> k.startsWith(emp114.getId() + ":EDUCATION_CERTIFICATE:"))) {
            saveDemoDocument(orgId, emp114, DocumentType.EDUCATION_CERTIFICATE, "demo-tanvi-degree-blurry.pdf",
                    DocumentStatus.REJECTED, hrManager.getId(),
                    "[DEMO] Unreadable degree scan flagged for human review; employee requested to re-upload clear PDF");
        }

        // EMP-113 OVERRIDDEN doc (reviewed & overridden via approval gate)
        Employee emp113 = employees.get("EMP-113");
        if (emp113 != null && existingKeys.stream().noneMatch(k -> k.startsWith(emp113.getId() + ":OTHER:"))) {
            saveDemoDocument(orgId, emp113, DocumentType.OTHER, "demo-ishita-utility-bill-address.pdf",
                    DocumentStatus.OVERRIDDEN, hrAdmin.getId(),
                    "[DEMO] Alternate address document accepted via human approval (no automated identity verification)");
        }

        // EMP-115 VERIFIED government ID (human HR review only)
        Employee emp115 = employees.get("EMP-115");
        if (emp115 != null && existingKeys.stream().noneMatch(k -> k.startsWith(emp115.getId() + ":GOVERNMENT_ID:"))) {
            saveDemoDocument(orgId, emp115, DocumentType.GOVERNMENT_ID, "demo-aditya-gov-id.pdf",
                    DocumentStatus.VERIFIED, hrAdmin.getId(),
                    "[DEMO] Verified by HR Admin visual review (automated OCR text check only; not legal verification)");
        }

        // EMP-110 RELIEVING_LETTER (completes all 7 DocumentType values)
        Employee emp110 = employees.get("EMP-110");
        if (emp110 != null && existingKeys.stream().noneMatch(k -> k.startsWith(emp110.getId() + ":RELIEVING_LETTER:"))) {
            saveDemoDocument(orgId, emp110, DocumentType.RELIEVING_LETTER, "demo-sanya-relieving-letter.pdf",
                    DocumentStatus.VERIFIED, hrAdmin.getId(),
                    "[DEMO] Final relieving letter issued upon completed offboarding");
        }

        // Guarantee at least one GENERAL workflow task
        if (taskRepository.findFiltered(orgId, WorkflowType.GENERAL, null, null).isEmpty()) {
            createTask(orgId, WorkflowType.GENERAL, null, null,
                    "[DEMO] Quarterly HR Compliance & Retention Audit",
                    "Review pending approvals and onboarding SLA compliance across departments",
                    TaskCategory.HR, false, TaskStatus.PENDING, LocalDate.now().plusDays(7),
                    hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
        }
    }

    void seedApprovalsAndItTickets(
            UUID orgId,
            User superAdmin,
            User hrAdmin,
            User hrManager,
            User itAdmin,
            Map<String, Employee> employees
    ) {
        List<Approval> existingApprovals = approvalRepository.findByOrganizationIdOrderByRequestedAtDesc(orgId);
        Set<ApprovalStatus> presentStatuses = new HashSet<>();
        for (Approval a : existingApprovals) {
            presentStatuses.add(a.getStatus());
        }

        Employee emp110 = employees.get("EMP-110");
        Employee emp113 = employees.get("EMP-113");
        Employee emp114 = employees.get("EMP-114");
        Employee emp116 = employees.get("EMP-116");
        Employee emp121 = employees.get("EMP-121");
        Employee emp106 = employees.get("EMP-106");
        Employee emp119 = employees.get("EMP-119");

        // Ensure APPROVED approval exists (completed offboarding final clearance)
        if (!presentStatuses.contains(ApprovalStatus.APPROVED) && emp110 != null) {
            Optional<OffboardingWorkflow> wf110 = offboardingRepository.findAllByOrganizationId(orgId).stream()
                    .filter(w -> w.getEmployee().getId().equals(emp110.getId()))
                    .findFirst();
            Approval approved = new Approval();
            approved.setOrganizationId(orgId);
            approved.setActionType(ApprovalActionType.OFFBOARDING_FINAL_CLEARANCE);
            approved.setTargetEntityType("OFFBOARDING_WORKFLOW");
            approved.setTargetEntityId(wf110.map(OffboardingWorkflow::getId).orElse(emp110.getId()));
            approved.setWorkflowType("OFFBOARDING");
            approved.setWorkflowId(wf110.map(OffboardingWorkflow::getId).orElse(null));
            approved.setStatus(ApprovalStatus.APPROVED);
            approved.setRequestedBy(hrAdmin.getId());
            approved.setApprovingUserId(superAdmin.getId());
            approved.setReason("[DEMO] Final clearance & relieving letter release for Sanya Malhotra (EMP-110)");
            approved.setDecisionNotes("[DEMO] Approved: All assets returned and IT access revoked.");
            approved.setPayloadJson("{\"demo\":true,\"employeeCode\":\"EMP-110\"}");
            approved.setDecidedAt(Instant.now().minus(15, ChronoUnit.DAYS));
            approvalRepository.save(approved);
        }

        // Ensure REJECTED approval exists
        if (!presentStatuses.contains(ApprovalStatus.REJECTED) && emp113 != null) {
            Approval rejected = new Approval();
            rejected.setOrganizationId(orgId);
            rejected.setActionType(ApprovalActionType.EMPLOYEE_STATUS_OVERRIDE);
            rejected.setTargetEntityType("EMPLOYEE");
            rejected.setTargetEntityId(emp113.getId());
            rejected.setWorkflowType("ONBOARDING");
            rejected.setStatus(ApprovalStatus.REJECTED);
            rejected.setRequestedBy(hrManager.getId());
            rejected.setApprovingUserId(hrAdmin.getId());
            rejected.setReason("[DEMO] Early ACTIVE lifecycle jump prior to mandatory ID verification");
            rejected.setDecisionNotes("[DEMO] Rejected: Mandatory HR document check must complete first.");
            rejected.setPayloadJson("{\"demo\":true,\"requestedStatus\":\"ACTIVE\"}");
            rejected.setDecidedAt(Instant.now().minus(2, ChronoUnit.DAYS));
            approvalRepository.save(rejected);
        }

        // Ensure CANCELLED approval exists
        if (!presentStatuses.contains(ApprovalStatus.CANCELLED) && emp116 != null) {
            Approval cancelled = new Approval();
            cancelled.setOrganizationId(orgId);
            cancelled.setActionType(ApprovalActionType.EXTERNAL_EMAIL_SEND);
            cancelled.setTargetEntityType("EMPLOYEE");
            cancelled.setTargetEntityId(emp116.getId());
            cancelled.setWorkflowType("ONBOARDING");
            cancelled.setStatus(ApprovalStatus.CANCELLED);
            cancelled.setRequestedBy(hrAdmin.getId());
            cancelled.setReason("[DEMO] Send external welcome pack email to Nikhil Bansal (EMP-116)");
            cancelled.setDecisionNotes("[DEMO] Cancelled after offer withdrawal.");
            cancelled.setPayloadJson("{\"demo\":true,\"template\":\"WELCOME_EMAIL\"}");
            cancelled.setDecidedAt(Instant.now().minus(1, ChronoUnit.DAYS));
            approvalRepository.save(cancelled);
        }

        // Ensure EXPIRED approval exists
        if (!presentStatuses.contains(ApprovalStatus.EXPIRED) && emp114 != null) {
            Approval expired = new Approval();
            expired.setOrganizationId(orgId);
            expired.setActionType(ApprovalActionType.DOCUMENT_STATUS_OVERRIDE);
            expired.setTargetEntityType("EMPLOYEE_DOCUMENT");
            expired.setTargetEntityId(emp114.getId());
            expired.setWorkflowType("ONBOARDING");
            expired.setStatus(ApprovalStatus.EXPIRED);
            expired.setRequestedBy(hrManager.getId());
            expired.setReason("[DEMO] Temporary document waiver window for Tanvi Kulkarni (EMP-114)");
            expired.setDecisionNotes("[DEMO] Approval window expired without action; employee asked to upload clear PDF.");
            expired.setExpiresAt(Instant.now().minus(1, ChronoUnit.DAYS));
            approvalRepository.save(expired);
        }

        // Ensure AWAITING_FINAL_APPROVAL offboarding approval for EMP-121
        if (emp121 != null && existingApprovals.stream().noneMatch(a -> emp121.getId().equals(a.getTargetEntityId())
                || (a.getReason() != null && a.getReason().contains("EMP-121")))) {
            Optional<OffboardingWorkflow> wf121 = offboardingRepository.findAllByOrganizationId(orgId).stream()
                    .filter(w -> w.getEmployee().getId().equals(emp121.getId()))
                    .findFirst();
            if (wf121.isPresent()) {
                Approval pendingFinal = new Approval();
                pendingFinal.setOrganizationId(orgId);
                pendingFinal.setActionType(ApprovalActionType.OFFBOARDING_FINAL_CLEARANCE);
                pendingFinal.setTargetEntityType("OFFBOARDING_WORKFLOW");
                pendingFinal.setTargetEntityId(wf121.get().getId());
                pendingFinal.setWorkflowType("OFFBOARDING");
                pendingFinal.setWorkflowId(wf121.get().getId());
                pendingFinal.setStatus(ApprovalStatus.PENDING);
                pendingFinal.setRequestedBy(hrAdmin.getId());
                pendingFinal.setReason("[DEMO] Final clearance & relieving letter release for Pooja Hegde (EMP-121)");
                pendingFinal.setPayloadJson("{\"demo\":true,\"employeeCode\":\"EMP-121\"}");
                pendingFinal.setExpiresAt(Instant.now().plus(5, ChronoUnit.DAYS));
                approvalRepository.save(pendingFinal);
            }
        }

        // Ensure PENDING DOCUMENT_STATUS_OVERRIDE approval exists for interactive override testing on EMP-114's document
        if (emp114 != null) {
            Optional<EmployeeDocument> emp114Doc = documentRepository.findByOrgAndEmployee(orgId, emp114.getId()).stream().findFirst();
            if (emp114Doc.isPresent() && !approvalRepository.existsByOrganizationIdAndActionTypeAndTargetEntityIdAndStatus(
                    orgId, ApprovalActionType.DOCUMENT_STATUS_OVERRIDE, emp114Doc.get().getId(), ApprovalStatus.PENDING)) {
                Approval pendingDocOverride = new Approval();
                pendingDocOverride.setOrganizationId(orgId);
                pendingDocOverride.setActionType(ApprovalActionType.DOCUMENT_STATUS_OVERRIDE);
                pendingDocOverride.setTargetEntityType("EMPLOYEE_DOCUMENT");
                pendingDocOverride.setTargetEntityId(emp114Doc.get().getId());
                pendingDocOverride.setWorkflowType("ONBOARDING");
                pendingDocOverride.setStatus(ApprovalStatus.PENDING);
                pendingDocOverride.setRequestedBy(hrManager.getId());
                pendingDocOverride.setReason("[DEMO] Override rejected education scan after verifying original transcript in person (EMP-114)");
                pendingDocOverride.setPayloadJson("{\"demo\":true,\"employeeCode\":\"EMP-114\"}");
                pendingDocOverride.setExpiresAt(Instant.now().plus(5, ChronoUnit.DAYS));
                approvalRepository.save(pendingDocOverride);
            }
        }

        // Seed IT Tickets covering laptop allocation, software access, email account, asset return, and failed retry edge case
        seedItTicket(orgId, emp106, "ONBOARDING", "EMAIL_ACCOUNT", "COMPLETED", "MEDIUM",
                "{\"demo\":true,\"email\":\"siddharth.joshi@acme-demo.peoplepilot.ai\"}", "demo-tkt-email-106");
        seedItTicket(orgId, emp106, "ONBOARDING", "SOFTWARE_ACCESS", "IN_PROGRESS", "MEDIUM",
                "{\"demo\":true,\"apps\":[\"Figma Enterprise\",\"Slack\",\"Linear\"]}", "demo-tkt-soft-106");
        seedItTicket(orgId, emp114, "ONBOARDING", "LAPTOP_ALLOCATION", "OPEN", "HIGH",
                "{\"demo\":true,\"hardware\":\"MacBook Pro 14 M3\",\"note\":\"Express shipping requested\"}", "demo-tkt-lap-114");
        seedItTicket(orgId, emp119, "OFFBOARDING", "ASSET_RETURN", "OPEN", "HIGH",
                "{\"demo\":true,\"assetTag\":\"DEMO-AST-103\",\"courier\":\"BlueDart pickup scheduled\"}", "demo-tkt-ret-119");
        seedItTicket(orgId, emp114, "ONBOARDING", "SOFTWARE_ACCESS", "FAILED", "MEDIUM",
                "{\"demo\":true,\"app\":\"AWS SSO\",\"error\":\"Upstream mock VPN timeout — safe retry queued\"}", "demo-tkt-fail-114");
    }

    private void seedItTicket(
            UUID orgId,
            Employee emp,
            String workflowType,
            String ticketType,
            String status,
            String priority,
            String detailsJson,
            String idempotencyKey
    ) {
        if (emp == null || itTicketRepository.findByOrganizationIdAndIdempotencyKey(orgId, idempotencyKey).isPresent()) {
            return;
        }
        ItTicket ticket = new ItTicket();
        ticket.setOrganizationId(orgId);
        ticket.setEmployeeId(emp.getId());
        ticket.setWorkflowType(workflowType);
        ticket.setTicketType(ticketType);
        ticket.setExternalRef("DEMO-IT-" + idempotencyKey.toUpperCase());
        ticket.setStatus(status);
        ticket.setPriority(priority);
        ticket.setDetailsJson(detailsJson);
        ticket.setIdempotencyKey(idempotencyKey);
        itTicketRepository.save(ticket);
    }

    void seedAssetsAndAssignments(UUID orgId, Map<String, Employee> employees) {
        Instant now = Instant.now();
        UUID ast1 = ensureAsset(orgId, "DEMO-AST-101", "LAPTOP", "MacBook Pro 14 M3", "C02DEMO101", "ASSIGNED", now);
        UUID ast2 = ensureAsset(orgId, "DEMO-AST-102", "LAPTOP", "MacBook Pro 16 M3", "C02DEMO102", "ASSIGNED", now);
        UUID ast3 = ensureAsset(orgId, "DEMO-AST-103", "LAPTOP", "ThinkPad X1 Carbon Gen 11", "PF4DEMO103", "RETURN_PENDING", now);
        UUID ast4 = ensureAsset(orgId, "DEMO-AST-104", "MONITOR", "Dell UltraSharp 27 USB-C", "CN0DEMO104", "AVAILABLE", now);
        UUID ast5 = ensureAsset(orgId, "DEMO-AST-105", "SECURITY_KEY", "YubiKey 5C NFC", "YK5DEMO105", "AVAILABLE", now);
        ensureAsset(orgId, "DEMO-AST-106", "LAPTOP", "ThinkPad T14s (2022)", "PF2DEMO106", "RETIRED", now);

        Employee emp103 = employees.get("EMP-103");
        Employee emp109 = employees.get("EMP-109");
        Employee emp119 = employees.get("EMP-119");
        Employee emp110 = employees.get("EMP-110");

        if (emp103 != null) {
            ensureAssetAssignment(orgId, ast1, emp103.getId(), now.minus(120, ChronoUnit.DAYS), null,
                    "[DEMO] Assigned primary engineering workstation");
        }
        if (emp109 != null) {
            ensureAssetAssignment(orgId, ast2, emp109.getId(), now.minus(21, ChronoUnit.DAYS), null,
                    "[DEMO] Assigned SRE laptop on onboarding completion");
        }
        if (emp119 != null) {
            ensureAssetAssignment(orgId, ast3, emp119.getId(), now.minus(300, ChronoUnit.DAYS), null,
                    "[DEMO] Return pending — offboarding asset pickup scheduled");
        }
        if (emp110 != null) {
            ensureAssetAssignment(orgId, ast4, emp110.getId(), now.minus(400, ChronoUnit.DAYS),
                    now.minus(15, ChronoUnit.DAYS), "[DEMO] Returned in good condition on final working day");
        }
        if (emp110 != null) {
            ensureAssetAssignment(orgId, ast5, emp110.getId(), now.minus(400, ChronoUnit.DAYS),
                    now.minus(15, ChronoUnit.DAYS), "[DEMO] Returned hardware token to IT security");
        }
    }

    private UUID ensureAsset(
            UUID orgId,
            String tag,
            String type,
            String model,
            String serial,
            String status,
            Instant now
    ) {
        List<UUID> existing = jdbcTemplate.query(
                "SELECT id FROM assets WHERE organization_id = ? AND asset_tag = ?",
                (rs, rowNum) -> UUID.fromString(rs.getString(1)),
                orgId, tag
        );
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        UUID id = UUID.randomUUID();
        Timestamp ts = Timestamp.from(now);
        jdbcTemplate.update(
                "INSERT INTO assets (id, organization_id, asset_tag, asset_type, model, serial_number, status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, orgId, tag, type, model, serial, status, ts, ts
        );
        return id;
    }

    private void ensureAssetAssignment(
            UUID orgId,
            UUID assetId,
            UUID employeeId,
            Instant assignedAt,
            Instant returnedAt,
            String notes
    ) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM asset_assignments WHERE organization_id = ? AND asset_id = ? AND employee_id = ?",
                Integer.class, orgId, assetId, employeeId
        );
        if (count != null && count > 0) {
            return;
        }
        jdbcTemplate.update(
                "INSERT INTO asset_assignments (id, organization_id, asset_id, employee_id, assigned_at, returned_at, condition_notes) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), orgId, assetId, employeeId,
                Timestamp.from(assignedAt),
                returnedAt != null ? Timestamp.from(returnedAt) : null,
                notes
        );
    }

    void seedNotificationsAndEmails(
            UUID orgId,
            User hrAdmin,
            User itAdmin,
            User engManager,
            User empUser
    ) {
        ensureNotification(orgId, hrAdmin.getId(), "[DEMO] 2 Offboarding Approvals Waiting",
                "Meera Iyer (EMP-107) and Pooja Hegde (EMP-121) have clearance approvals pending HR sign-off.",
                "ACTION_REQUIRED", false, "/approvals");
        ensureNotification(orgId, hrAdmin.getId(), "[DEMO] Overdue Onboarding Document Task",
                "Siddharth Joshi (EMP-106) has an overdue PAN card document task.",
                "WARNING", false, "/tasks");
        ensureNotification(orgId, itAdmin.getId(), "[DEMO] MacBook Pro & VPN Provisioning Queue",
                "2 onboarding IT provisioning requests need hardware/VPN setup.",
                "INFO", false, "/onboarding");
        ensureNotification(orgId, engManager.getId(), "[DEMO] Manager Exit Clearance Requested",
                "Please sign off codebase handover checklist for Pranav Verma (EMP-118).",
                "WARNING", true, "/offboarding");
        ensureNotification(orgId, empUser.getId(), "[DEMO] Verified Government ID",
                "HR Operations marked your Government ID document as verified.",
                "INFO", true, "/documents");

        seedEmailLog(orgId, "siddharth.joshi@acme-demo.peoplepilot.ai", "WELCOME_EMAIL",
                "[DEMO] Welcome to Acme Technologies!",
                "Hi Siddharth, we are excited to welcome you as Product Designer...",
                "SENT_DEMO", null, "demo-email-welcome-106");
        seedEmailLog(orgId, "kavya.menon@acme-demo.peoplepilot.ai", "DOCUMENT_REMINDER",
                "[DEMO] Action Required: Upload Government ID before joining",
                "Hi Kavya, please upload your Government ID ahead of your joining date...",
                "SENT_DEMO", null, "demo-email-rem-108");
        seedEmailLog(orgId, "karthik.subramanian@acme-demo.peoplepilot.ai", "ORIENTATION_INVITE",
                "[DEMO] Draft: Day-1 Engineering Orientation Invite",
                "Draft orientation calendar summary queued for HR review...",
                "DRAFT", null, "demo-email-draft-112");
        seedEmailLog(orgId, "nikhil.bansal@acme-demo.peoplepilot.ai", "WELCOME_EMAIL",
                "[DEMO] Offer & Onboarding Update",
                "Initial email queued before cancellation...",
                "FAILED", "[DEMO] Simulated SMTP 421 temporary deferral — retry scheduled", "demo-email-fail-116");
    }

    private void ensureNotification(
            UUID orgId,
            UUID recipientUserId,
            String title,
            String message,
            String severity,
            boolean isRead,
            String linkUrl
    ) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE organization_id = ? AND recipient_user_id = ? AND title = ?",
                Integer.class, orgId, recipientUserId, title
        );
        if (count != null && count > 0) {
            return;
        }
        jdbcTemplate.update(
                "INSERT INTO notifications (id, organization_id, recipient_user_id, title, message, severity, is_read, link_url, created_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), orgId, recipientUserId, title, message, severity, isRead, linkUrl, Timestamp.from(Instant.now())
        );
    }

    private void seedEmailLog(
            UUID orgId,
            String recipientEmail,
            String template,
            String subject,
            String preview,
            String status,
            String errorMessage,
            String idempotencyKey
    ) {
        if (emailLogRepository.findByOrganizationIdAndIdempotencyKey(orgId, idempotencyKey).isPresent()) {
            return;
        }
        EmailLog logEntry = new EmailLog();
        logEntry.setOrganizationId(orgId);
        logEntry.setRecipientEmail(recipientEmail);
        logEntry.setTemplateName(template);
        logEntry.setSubject(subject);
        logEntry.setBodyPreview(preview);
        logEntry.setStatus(status);
        logEntry.setProviderMode("MOCK_DEMO");
        logEntry.setErrorMessage(errorMessage);
        logEntry.setIdempotencyKey(idempotencyKey);
        emailLogRepository.save(logEntry);
    }

    void seedAllSevenAgentsAndCopilot(
            UUID orgId,
            User hrAdmin,
            User itAdmin,
            Map<String, Employee> employees
    ) {
        List<AgentExecution> existing = agentExecutionRepository.findByOrganizationIdOrderByStartedAtDesc(orgId);
        Set<String> presentAgents = new HashSet<>();
        Set<AgentExecutionStatus> presentStatuses = new HashSet<>();
        boolean hasFailedOrTimeout = false;
        for (AgentExecution ex : existing) {
            presentAgents.add(ex.getAgentName());
            presentStatuses.add(ex.getStatus());
            if (ex.getStatus() == AgentExecutionStatus.FAILED) {
                hasFailedOrTimeout = true;
            }
        }
        Instant now = Instant.now();

        if (!presentAgents.contains("ONBOARDING_AGENT")) {
            AgentExecution exec = saveExecution(orgId, hrAdmin.getId(), "ONBOARDING_AGENT",
                    "[DEMO] Create joining checklist and schedule orientation for Karthik Subramanian (EMP-112)",
                    "{\"steps\":[\"Create checklist\",\"Schedule Day-1 orientation\"]}",
                    "Completed", AgentExecutionStatus.COMPLETED,
                    "[DEMO] Generated onboarding checklist and scheduled orientation slot via Demo Calendar Adapter.",
                    null, now.minus(55, ChronoUnit.MINUTES), now.minus(54, ChronoUnit.MINUTES));
            createToolCall(orgId, exec.getId(), "ONBOARDING_AGENT", "calendar-mcp", "create_calendar_event",
                    "{\"title\":\"Day-1 Orientation\",\"demo\":true}", "{\"eventStatus\":\"CREATED_DEMO\"}",
                    ToolCallStatus.SUCCESS, "demo-tc-onb-cal", 145L, now.minus(55, ChronoUnit.MINUTES));
            createToolCall(orgId, exec.getId(), "ONBOARDING_AGENT", "task-management-mcp", "assign_task",
                    "{\"task\":\"Assign Buddy\",\"assigneeRole\":\"MANAGER\"}", "{\"assigned\":true}",
                    ToolCallStatus.SUCCESS, "demo-tc-onb-task", 92L, now.minus(54, ChronoUnit.MINUTES));
        }

        if (!presentAgents.contains("DOCUMENT_AGENT")) {
            Employee emp114 = employees.get("EMP-114");
            AgentExecution exec = saveExecution(orgId, hrAdmin.getId(), "DOCUMENT_AGENT",
                    "[DEMO] Classify uploaded degree certificate for Tanvi Kulkarni (EMP-114)",
                    "{\"steps\":[\"Extract PDF metadata\",\"Flag blurry scan for HR review\"]}",
                    "Flagged for human HR review", AgentExecutionStatus.COMPLETED,
                    "[DEMO] Detected unreadable education scan; flagged for manual HR review without automatic rejection.",
                    null, now.minus(48, ChronoUnit.MINUTES), now.minus(47, ChronoUnit.MINUTES));
            createToolCall(orgId, exec.getId(), "DOCUMENT_AGENT", "document-mcp", "classify_document",
                    "{\"employeeId\":\"" + (emp114 != null ? emp114.getId() : "emp-114") + "\",\"demo\":true}",
                    "{\"detectedType\":\"EDUCATION_CERTIFICATE\",\"readability\":\"LOW\",\"requiresHumanReview\":true}",
                    ToolCallStatus.SUCCESS, "demo-tc-doc-cls", 210L, now.minus(48, ChronoUnit.MINUTES));
        }

        if (!presentAgents.contains("IT_OPERATIONS_AGENT") || !hasFailedOrTimeout) {
            Employee emp114 = employees.get("EMP-114");
            AgentExecution exec = saveExecution(orgId, itAdmin.getId(), "IT_OPERATIONS_AGENT",
                    "[DEMO] Provision AWS SSO & VPN seats for Tanvi Kulkarni (EMP-114)",
                    "{\"steps\":[\"Check open IT tickets\",\"Call AWS SSO provisioning endpoint\"]}",
                    "Failed on external IT ticketing timeout", AgentExecutionStatus.FAILED,
                    null,
                    "[DEMO] Upstream IT ticketing mock timeout after 5000ms while requesting AWS SSO provisioning; safe retry ticket created.",
                    now.minus(35, ChronoUnit.MINUTES), now.minus(34, ChronoUnit.MINUTES));
            createToolCall(orgId, exec.getId(), "IT_OPERATIONS_AGENT", "it-operations-mcp", "request_software_access",
                    "{\"employeeId\":\"" + (emp114 != null ? emp114.getId() : "emp-114") + "\",\"app\":\"AWS_SSO\",\"demo\":true}",
                    "{\"error\":\"Upstream timeout after 5000ms\"}",
                    ToolCallStatus.TIMEOUT, "demo-tc-it-timeout", 5004L, now.minus(35, ChronoUnit.MINUTES));
        }

        if (!presentAgents.contains("HR_KNOWLEDGE_AGENT")) {
            AgentExecution exec = saveExecution(orgId, hrAdmin.getId(), "HR_KNOWLEDGE_AGENT",
                    "[DEMO] Answer employee question about parental leave & IT asset return policy",
                    "{\"steps\":[\"Query approved HR policy chunks\",\"Return grounded citations\"]}",
                    "Answered with policy citations", AgentExecutionStatus.COMPLETED,
                    "[DEMO] Grounded answer returned citing Annual & Sick Leave Policy and IT Asset Policy.",
                    null, now.minus(18, ChronoUnit.MINUTES), now.minus(17, ChronoUnit.MINUTES));
            createToolCall(orgId, exec.getId(), "HR_KNOWLEDGE_AGENT", "hr-database-mcp", "search_employees",
                    "{\"query\":\"policy_context\",\"demo\":true}", "{\"chunksRetrieved\":2}",
                    ToolCallStatus.SUCCESS, "demo-tc-rag-1", 78L, now.minus(18, ChronoUnit.MINUTES));
        }

        if (!presentStatuses.contains(AgentExecutionStatus.QUEUED)) {
            saveExecution(orgId, hrAdmin.getId(), "HR_SUPERVISOR_AGENT",
                    "[DEMO] Batch weekly onboarding reminder digest (queued job)",
                    "{\"steps\":[\"Gather incomplete onboarding tasks\",\"Send weekly HR summary\"]}",
                    "Queued for execution", AgentExecutionStatus.QUEUED,
                    "[DEMO] Execution queued awaiting worker slot.", null, now.minus(2, ChronoUnit.MINUTES), null);
        }

        if (!presentStatuses.contains(AgentExecutionStatus.RUNNING)) {
            AgentExecution runEx = saveExecution(orgId, hrAdmin.getId(), "ONBOARDING_AGENT",
                    "[DEMO] Provision Day-1 orientation and workspace seats for Aditya Nair (EMP-115)",
                    "{\"steps\":[\"Verify documents\",\"Schedule orientation\",\"Verify IT ticket completion\"]}",
                    "Verifying IT workspace provisioning", AgentExecutionStatus.RUNNING,
                    "[DEMO] Active onboarding checks running.", null, now.minus(1, ChronoUnit.MINUTES), null);
            createToolCall(orgId, runEx.getId(), "DOCUMENT_AGENT", "document-mcp", "classify_document",
                    "{\"fileName\":\"corrupted-scan.pdf\",\"demo\":true}", "{\"error\":\"Unreadable PDF stream; flagged for human check\"}",
                    ToolCallStatus.FAILED, "demo-tc-doc-fail", 155L, now.minus(1, ChronoUnit.MINUTES));
        }

        if (!presentStatuses.contains(AgentExecutionStatus.CANCELLED)) {
            saveExecution(orgId, hrAdmin.getId(), "COMMUNICATION_AGENT",
                    "[DEMO] Draft external welcome mail for Nikhil Bansal (EMP-116)",
                    "{\"steps\":[\"Draft welcome mail\",\"Await offer confirmation\"]}",
                    "Cancelled after offer withdrawal", AgentExecutionStatus.CANCELLED,
                    "[DEMO] Cancelled cleanly before external delivery.", null, now.minus(30, ChronoUnit.MINUTES), now.minus(29, ChronoUnit.MINUTES));
        }

        // Seed a second Copilot session showcasing Offboarding + Approval Card flow
        List<ChatSession> sessions = chatSessionRepository.findByOrganizationIdAndUserIdOrderByLastMessageAtDesc(orgId, hrAdmin.getId());
        if (sessions.size() < 2) {
            Optional<AgentExecution> offExec = agentExecutionRepository.findByOrganizationIdOrderByStartedAtDesc(orgId).stream()
                    .filter(e -> "OFFBOARDING_AGENT".equals(e.getAgentName()))
                    .findFirst();
            ChatSession s2 = new ChatSession();
            s2.setOrganizationId(orgId);
            s2.setUserId(hrAdmin.getId());
            s2.setTitle("[DEMO] Meera Iyer Account Deactivation Gate");
            s2.setLastMessageAt(now.minus(8, ChronoUnit.MINUTES));
            s2 = chatSessionRepository.save(s2);

            ChatMessage u = new ChatMessage();
            u.setOrganizationId(orgId);
            u.setSessionId(s2.getId());
            u.setSenderRole("USER");
            u.setContent("Check Meera Iyer (EMP-107) offboarding status and deactivate SSO if ready.");
            chatMessageRepository.save(u);

            ChatMessage a = new ChatMessage();
            a.setOrganizationId(orgId);
            a.setSessionId(s2.getId());
            a.setSenderRole("ASSISTANT");
            a.setContent("[DEMO] Manager handover and ThinkPad return are complete, but SSO & email deactivation is blocked by human approval. Please approve or reject the pending OFFBOARDING_ACCOUNT_DEACTIVATION request.");
            offExec.ifPresent(ex -> a.setExecutionId(ex.getId()));
            a.setMetadataJson("{\"demo\":true,\"requiresApproval\":true,\"actionType\":\"OFFBOARDING_ACCOUNT_DEACTIVATION\"}");
            chatMessageRepository.save(a);
        }
    }

    void seedAuditLogs(UUID orgId, User hrAdmin, User itAdmin, Map<String, Employee> employees) {
        if (auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId, org.springframework.data.domain.PageRequest.of(0, 1)).hasContent()) {
            return;
        }
        Employee emp106 = employees.get("EMP-106");
        Employee emp107 = employees.get("EMP-107");
        Employee emp110 = employees.get("EMP-110");
        saveAudit(orgId, hrAdmin.getId(), "USER", "ONBOARDING_STARTED", "ONBOARDING_WORKFLOW",
                emp106 != null ? emp106.getId() : null, "{\"demo\":true,\"employeeCode\":\"EMP-106\"}");
        saveAudit(orgId, hrAdmin.getId(), "USER", "OFFBOARDING_INITIATED", "OFFBOARDING_WORKFLOW",
                emp107 != null ? emp107.getId() : null, "{\"demo\":true,\"employeeCode\":\"EMP-107\"}");
        saveAudit(orgId, null, "AI_AGENT", "TOOL_BLOCKED_BY_APPROVAL", "IT_TICKET",
                emp107 != null ? emp107.getId() : null, "{\"demo\":true,\"tool\":\"request_account_deactivation\"}");
        saveAudit(orgId, itAdmin.getId(), "USER", "ASSET_RETURN_RECORDED", "ASSET",
                emp110 != null ? emp110.getId() : null, "{\"demo\":true,\"assetTag\":\"DEMO-AST-104\"}");
        saveAudit(orgId, hrAdmin.getId(), "USER", "INTEGRATION_CONFIGURED", "INTEGRATION",
                null, "{\"demo\":true,\"mode\":\"MOCK_DEMO\"}");
        saveAudit(orgId, null, "AI_AGENT", "PROMPT_INJECTION_BLOCKED", "AI_GUARDRAIL",
                null, "{\"demo\":true,\"reason\":\"Blocked instruction override attempt inside uploaded document\",\"piiRedacted\":true}");
        saveAudit(orgId, itAdmin.getId(), "USER", "UNAUTHORIZED_DEACTIVATION_BLOCKED", "OFFBOARDING_WORKFLOW",
                emp107 != null ? emp107.getId() : null, "{\"demo\":true,\"reason\":\"Deactivation attempted prior to APPROVED approval gate\"}");
    }

    private void saveAudit(
            UUID orgId,
            UUID actorUserId,
            String actorType,
            String action,
            String entityType,
            UUID entityId,
            String detailsJson
    ) {
        AuditLog entry = new AuditLog();
        entry.setOrganizationId(orgId);
        entry.setActorUserId(actorUserId);
        entry.setActorType(actorType);
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        entry.setDetailsJson(detailsJson);
        auditLogRepository.save(entry);
    }

    private AgentExecution saveExecution(
            UUID orgId,
            UUID userId,
            String agentName,
            String originalRequest,
            String planJson,
            String currentStep,
            AgentExecutionStatus status,
            String summary,
            String errorMessage,
            Instant startedAt,
            Instant completedAt
    ) {
        AgentExecution ex = new AgentExecution();
        ex.setOrganizationId(orgId);
        ex.setInitiatedByUserId(userId);
        ex.setAgentName(agentName);
        ex.setOriginalRequest(originalRequest);
        ex.setExecutionPlanJson(planJson);
        ex.setCurrentStep(currentStep);
        ex.setStatus(status);
        ex.setSummary(summary);
        ex.setErrorMessage(errorMessage);
        ex.setStartedAt(startedAt);
        ex.setCompletedAt(completedAt);
        return agentExecutionRepository.save(ex);
    }

    private void saveDemoDocument(
            UUID orgId,
            Employee employee,
            DocumentType type,
            String fileName,
            DocumentStatus status,
            UUID reviewedBy,
            String notes
    ) {
        byte[] pdfBytes = ("%PDF-1.4\n% [DEMO] PeoplePilot AI sample document: " + fileName + "\n%%EOF\n")
                .getBytes(StandardCharsets.US_ASCII);
        DocumentStorageProvider.StoredDocument stored = storageProvider.storeBytes(
                orgId.toString(),
                employee.getId().toString(),
                fileName,
                "application/pdf",
                pdfBytes
        );
        EmployeeDocument doc = new EmployeeDocument();
        doc.setOrganizationId(orgId);
        doc.setEmployee(employee);
        doc.setDocumentType(type);
        doc.setFileName(stored.sanitizedFileName());
        doc.setStorageKey(stored.storageKey());
        doc.setMimeType(stored.mimeType());
        doc.setFileSizeBytes(stored.fileSizeBytes());
        doc.setSha256Checksum(stored.sha256Checksum());
        doc.setStatus(status);
        doc.setNotes(notes);
        if (reviewedBy != null) {
            doc.setReviewedBy(reviewedBy);
            doc.setReviewedAt(Instant.now().minus(1, ChronoUnit.DAYS));
        }
        documentRepository.save(doc);
    }

    void createTask(
            UUID orgId,
            WorkflowType wfType,
            UUID wfId,
            Employee employee,
            String title,
            String description,
            TaskCategory category,
            boolean mandatory,
            TaskStatus status,
            LocalDate dueDate,
            UUID assigneeUserId,
            String assigneeRole,
            UUID assignedBy
    ) {
        WorkflowTask task = new WorkflowTask();
        task.setOrganizationId(orgId);
        task.setWorkflowType(wfType);
        task.setWorkflowId(wfId);
        task.setEmployee(employee);
        task.setTitle(title);
        task.setDescription(description);
        task.setCategory(category);
        task.setMandatory(mandatory);
        task.setStatus(status);
        task.setDueDate(dueDate);
        if (status == TaskStatus.COMPLETED) {
            task.setCompletedAt(Instant.now().minus(1, ChronoUnit.DAYS));
            task.setCompletedBy(assigneeUserId);
        }
        task = taskRepository.save(task);

        TaskAssignment assignment = new TaskAssignment();
        assignment.setOrganizationId(orgId);
        assignment.setTask(task);
        assignment.setAssigneeUserId(assigneeUserId);
        assignment.setAssigneeRole(assigneeRole);
        assignment.setAssignedBy(assignedBy);
        taskAssignmentRepository.save(assignment);
    }

    void createToolCall(
            UUID orgId,
            UUID executionId,
            String agentName,
            String mcpServer,
            String toolName,
            String argsJson,
            String resultJson,
            ToolCallStatus status,
            String idempotencyKey,
            long durationMs,
            Instant calledAt
    ) {
        AgentToolCall call = new AgentToolCall();
        call.setOrganizationId(orgId);
        call.setExecutionId(executionId);
        call.setAgentName(agentName);
        call.setMcpServer(mcpServer);
        call.setToolName(toolName);
        call.setArgumentsRedactedJson(argsJson);
        call.setResultSummaryJson(resultJson);
        call.setStatus(status);
        call.setIdempotencyKey(idempotencyKey);
        call.setDurationMs(durationMs);
        call.setCalledAt(calledAt);
        agentToolCallRepository.save(call);
    }

    Map<String, Long> collectAll24TableCounts() {
        List<String> tables = List.of(
                "organizations", "users", "roles", "user_roles", "employees", "departments",
                "employee_documents", "onboarding_workflows", "offboarding_workflows",
                "workflow_tasks", "task_assignments", "approvals", "it_tickets",
                "assets", "asset_assignments", "notifications", "email_logs",
                "agent_executions", "agent_tool_calls", "chat_sessions", "chat_messages",
                "hr_knowledge_documents", "audit_logs", "integrations"
        );
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String table : tables) {
            Long cnt = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
            counts.put(table, cnt != null ? cnt : 0L);
        }
        return counts;
    }
}
