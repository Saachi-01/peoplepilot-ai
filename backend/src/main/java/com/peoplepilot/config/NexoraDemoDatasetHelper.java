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
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Idempotent [DEMO] record builder for `nexora-demo` workflows, tasks, documents,
 * approvals, IT tickets, notifications, audit feed, and simulated AI executions.
 */
@Component
class NexoraDemoDatasetHelper {

    private final OnboardingWorkflowRepository onboardingRepository;
    private final OffboardingWorkflowRepository offboardingRepository;
    private final WorkflowTaskRepository taskRepository;
    private final TaskAssignmentRepository taskAssignmentRepository;
    private final ApprovalRepository approvalRepository;
    private final EmployeeDocumentRepository documentRepository;
    private final DocumentStorageProvider storageProvider;
    private final ItTicketRepository itTicketRepository;
    private final EmailLogRepository emailLogRepository;
    private final AgentExecutionRepository executionRepository;
    private final AgentToolCallRepository toolCallRepository;
    private final ChatSessionRepository chatSessionRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final AuditLogRepository auditLogRepository;
    private final JdbcTemplate jdbcTemplate;

    NexoraDemoDatasetHelper(
            OnboardingWorkflowRepository onboardingRepository,
            OffboardingWorkflowRepository offboardingRepository,
            WorkflowTaskRepository taskRepository,
            TaskAssignmentRepository taskAssignmentRepository,
            ApprovalRepository approvalRepository,
            EmployeeDocumentRepository documentRepository,
            DocumentStorageProvider storageProvider,
            ItTicketRepository itTicketRepository,
            EmailLogRepository emailLogRepository,
            AgentExecutionRepository executionRepository,
            AgentToolCallRepository toolCallRepository,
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
        this.executionRepository = executionRepository;
        this.toolCallRepository = toolCallRepository;
        this.chatSessionRepository = chatSessionRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.auditLogRepository = auditLogRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    void seedNexoraWorkflowsAndData(
            UUID orgId,
            User superAdmin,
            User hrAdmin,
            User hrManager,
            User itAdmin,
            User prodManager,
            User empUser,
            Map<String, Employee> employees
    ) {
        Map<String, OnboardingWorkflow> onbByCode = seedOnboarding(orgId, hrAdmin, employees);
        Map<String, OffboardingWorkflow> offByCode = seedOffboarding(orgId, hrAdmin, employees);
        seedDocuments(orgId, hrAdmin, hrManager, employees);
        seedTasks(orgId, hrAdmin, hrManager, itAdmin, prodManager, empUser, employees, onbByCode, offByCode);
        seedApprovalsAndTickets(orgId, superAdmin, hrAdmin, hrManager, itAdmin, employees, onbByCode, offByCode);
        seedAssetsAndEmails(orgId, employees);
        seedNotifications(orgId, hrAdmin, hrManager, itAdmin, prodManager, empUser);
        seedAiExecutionsAndCopilot(orgId, hrAdmin, itAdmin, employees, onbByCode, offByCode);
        seedAuditFeed(orgId, hrAdmin, itAdmin, employees);
    }

    private Map<String, OnboardingWorkflow> seedOnboarding(UUID orgId, User hrAdmin, Map<String, Employee> employees) {
        Map<UUID, OnboardingWorkflow> existing = new HashMap<>();
        for (OnboardingWorkflow wf : onboardingRepository.findAllByOrganizationId(orgId)) {
            existing.put(wf.getEmployee().getId(), wf);
        }

        record Spec(String code, OnboardingStatus status, int progress, int joiningOffsetDays) {}
        List<Spec> specs = List.of(
                new Spec("EMP1024", OnboardingStatus.AWAITING_IT_SETUP, 85, 2),
                new Spec("EMP1019", OnboardingStatus.COMPLETED, 100, -18),
                new Spec("EMP1020", OnboardingStatus.AWAITING_DOCUMENTS, 65, 6),
                new Spec("EMP1025", OnboardingStatus.AWAITING_APPROVAL, 45, 5),
                new Spec("EMP1021", OnboardingStatus.AWAITING_IT_SETUP, 90, 3),
                new Spec("EMP1023", OnboardingStatus.IN_PROGRESS, 30, 8),
                new Spec("EMP1026", OnboardingStatus.AWAITING_DOCUMENTS, 75, 4),
                new Spec("EMP1027", OnboardingStatus.COMPLETED, 100, -10),
                new Spec("EMP1028", OnboardingStatus.INITIATED, 15, 11),
                new Spec("EMP1029", OnboardingStatus.DRAFT, 0, 15)
        );

        Map<String, OnboardingWorkflow> result = new LinkedHashMap<>();
        for (Spec s : specs) {
            Employee emp = employees.get(s.code());
            if (emp == null) continue;
            OnboardingWorkflow wf = existing.get(emp.getId());
            if (wf == null) {
                wf = new OnboardingWorkflow();
                wf.setOrganizationId(orgId);
                wf.setEmployee(emp);
                wf.setStatus(s.status());
                wf.setInitiatedBy(hrAdmin.getId());
                wf.setTargetJoiningDate(LocalDate.now().plusDays(s.joiningOffsetDays()));
                wf.setProgressPercent(s.progress());
                wf.setMandatoryTaskConfigJson("{\"demo\":true,\"org\":\"nexora-demo\"}");
                if (s.status() != OnboardingStatus.DRAFT) {
                    wf.setStartedAt(Instant.now().minus(3, ChronoUnit.DAYS));
                }
                if (s.status() == OnboardingStatus.COMPLETED) {
                    wf.setCompletedAt(Instant.now().minus(1, ChronoUnit.DAYS));
                }
                wf = onboardingRepository.save(wf);
            }
            result.put(s.code(), wf);
        }
        return result;
    }

    private Map<String, OffboardingWorkflow> seedOffboarding(UUID orgId, User hrAdmin, Map<String, Employee> employees) {
        Map<UUID, OffboardingWorkflow> existing = new HashMap<>();
        for (OffboardingWorkflow wf : offboardingRepository.findAllByOrganizationId(orgId)) {
            existing.put(wf.getEmployee().getId(), wf);
        }

        record Spec(String code, OffboardingStatus status, int progress, boolean mgr, boolean asset, boolean it, boolean hr, LocalDate lwd, String reason) {}
        List<Spec> specs = List.of(
                new Spec("EMP1015", OffboardingStatus.ASSET_RETURN_PENDING, 45, true, false, false, false, LocalDate.of(2026, 12, 20), "[DEMO] Relocation & career transition"),
                new Spec("EMP1018", OffboardingStatus.IT_CLEARANCE_PENDING, 65, true, true, false, false, LocalDate.of(2026, 12, 25), "[DEMO] Higher studies"),
                new Spec("EMP1022", OffboardingStatus.AWAITING_FINAL_APPROVAL, 85, true, true, true, false, LocalDate.of(2026, 12, 31), "[DEMO] Joining family business")
        );

        Map<String, OffboardingWorkflow> result = new LinkedHashMap<>();
        for (Spec s : specs) {
            Employee emp = employees.get(s.code());
            if (emp == null) continue;
            OffboardingWorkflow wf = existing.get(emp.getId());
            if (wf == null) {
                wf = new OffboardingWorkflow();
                wf.setOrganizationId(orgId);
                wf.setEmployee(emp);
                wf.setStatus(s.status());
                wf.setExitType("RESIGNATION");
                wf.setExitReason(s.reason());
                wf.setResignationDate(s.lwd().minusDays(30));
                wf.setLastWorkingDay(s.lwd());
                wf.setReportingManagerId(emp.getReportingManager() != null ? emp.getReportingManager().getId() : null);
                wf.setInitiatedBy(hrAdmin.getId());
                wf.setProgressPercent(s.progress());
                wf.setManagerCleared(s.mgr());
                wf.setAssetReturned(s.asset());
                wf.setItCleared(s.it());
                wf.setHrCleared(s.hr());
                wf.setStartedAt(Instant.now().minus(7, ChronoUnit.DAYS));
                wf = offboardingRepository.save(wf);
            }
            result.put(s.code(), wf);
        }
        return result;
    }

    private void seedDocuments(UUID orgId, User hrAdmin, User hrManager, Map<String, Employee> employees) {
        if (!documentRepository.findAllByOrganizationId(orgId).isEmpty()) return;

        saveDoc(orgId, employees.get("EMP1024"), DocumentType.GOVERNMENT_ID, "demo-rahul-sharma-aadhaar.pdf", DocumentStatus.VERIFIED, hrAdmin.getId(), "[DEMO] Aadhaar ID checked by HR (visual check only; not legal verification)");
        saveDoc(orgId, employees.get("EMP1024"), DocumentType.TAX_FORM, "demo-rahul-sharma-pan.pdf", DocumentStatus.UNDER_REVIEW, null, "[DEMO] PAN card uploaded for verification");
        saveDoc(orgId, employees.get("EMP1024"), DocumentType.OFFER_LETTER, "demo-rahul-sharma-offer-letter.pdf", DocumentStatus.VERIFIED, hrAdmin.getId(), "[DEMO] Signed Offer Letter");
        saveDoc(orgId, employees.get("EMP1019"), DocumentType.EDUCATION_CERTIFICATE, "demo-simran-kaur-degree.pdf", DocumentStatus.VERIFIED, hrManager.getId(), "[DEMO] Verified educational certificate");
        saveDoc(orgId, employees.get("EMP1019"), DocumentType.BANK_DETAILS, "demo-simran-kaur-bank-details.pdf", DocumentStatus.VERIFIED, hrAdmin.getId(), "[DEMO] Payroll bank mandate verified");
        saveDoc(orgId, employees.get("EMP1020"), DocumentType.OTHER, "demo-dev-malhotra-employment-agreement.pdf", DocumentStatus.UPLOADED, null, "[DEMO] Employment Agreement awaiting HR review");
        saveDoc(orgId, employees.get("EMP1026"), DocumentType.TAX_FORM, "demo-yash-arora-pan-blurry.pdf", DocumentStatus.REJECTED, hrManager.getId(), "[DEMO] Blurry PAN scan flagged for HR review; re-upload or override requested");
        saveDoc(orgId, employees.get("EMP1015"), DocumentType.RELIEVING_LETTER, "demo-vikram-sethi-relieving-draft.pdf", DocumentStatus.UPLOADED, null, "[DEMO] Draft Experience & Relieving Letter pending final exit");
        saveDoc(orgId, employees.get("EMP1025"), DocumentType.OTHER, "demo-tanya-gupta-resume.pdf", DocumentStatus.VERIFIED, hrManager.getId(), "[DEMO] Candidate Resume & background packet");
    }

    private void saveDoc(UUID orgId, Employee emp, DocumentType type, String fileName, DocumentStatus status, UUID reviewedBy, String notes) {
        if (emp == null) return;
        byte[] pdfBytes = ("%PDF-1.4\n% [DEMO] Nexora Technologies sample document: " + fileName + "\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);
        DocumentStorageProvider.StoredDocument stored = storageProvider.storeBytes(orgId.toString(), emp.getId().toString(), fileName, "application/pdf", pdfBytes);
        EmployeeDocument doc = new EmployeeDocument();
        doc.setOrganizationId(orgId);
        doc.setEmployee(emp);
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

    private void seedTasks(
            UUID orgId,
            User hrAdmin,
            User hrManager,
            User itAdmin,
            User prodManager,
            User empUser,
            Map<String, Employee> employees,
            Map<String, OnboardingWorkflow> onbByCode,
            Map<String, OffboardingWorkflow> offByCode
    ) {
        if (taskRepository.findFiltered(orgId, null, null, null).stream()
                .anyMatch(t -> t.getDescription() != null && t.getDescription().startsWith("[DEMO]"))) {
            return;
        }

        UUID onb1024 = idOf(onbByCode.get("EMP1024"));
        UUID onb1020 = idOf(onbByCode.get("EMP1020"));
        UUID onb1021 = idOf(onbByCode.get("EMP1021"));
        UUID onb1023 = idOf(onbByCode.get("EMP1023"));
        UUID onb1025 = idOf(onbByCode.get("EMP1025"));
        UUID onb1026 = idOf(onbByCode.get("EMP1026"));
        UUID onb1028 = idOf(onbByCode.get("EMP1028"));
        UUID off1015 = offIdOf(offByCode.get("EMP1015"));
        UUID off1018 = offIdOf(offByCode.get("EMP1018"));
        UUID off1022 = offIdOf(offByCode.get("EMP1022"));

        // Overdue tasks (4 total so Dashboard Overdue Tasks = 4!)
        task(orgId, WorkflowType.ONBOARDING, onb1024, employees.get("EMP1024"), "Verify Rahul Sharma's PAN document", "[DEMO] Cross-check PAN document upload and tax details", TaskCategory.DOCUMENT, true, TaskStatus.IN_PROGRESS, LocalDate.now().minusDays(2), hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1020, employees.get("EMP1020"), "Collect employee agreement", "[DEMO] Signed employment agreement overdue ahead of joining", TaskCategory.DOCUMENT, true, TaskStatus.PENDING, LocalDate.now().minusDays(1), hrManager.getId(), "HR_MANAGER", hrAdmin.getId());
        task(orgId, WorkflowType.OFFBOARDING, off1015, employees.get("EMP1015"), "Retrieve laptop from exiting employee", "[DEMO] Overdue courier pickup for Vikram Sethi ThinkPad", TaskCategory.IT, true, TaskStatus.PENDING, LocalDate.now().minusDays(3), itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.OFFBOARDING, off1018, employees.get("EMP1018"), "Conduct exit interview with Pooja Nair", "[DEMO] Overdue HR exit interview summary", TaskCategory.HR, true, TaskStatus.IN_PROGRESS, LocalDate.now().minusDays(1), hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());

        // Active / Pending / In-Progress / Completed tasks (22 total!)
        task(orgId, WorkflowType.ONBOARDING, onb1021, employees.get("EMP1021"), "Allocate laptop to Karan Mehta", "[DEMO] Prepare MacBook Pro 14 M3 & dock for DevOps Engineer", TaskCategory.IT, true, TaskStatus.IN_PROGRESS, LocalDate.now().plusDays(1), itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1023, employees.get("EMP1023"), "Create company email for Nisha Verma", "[DEMO] Provision nisha.verma@nexora.example & Okta SSO", TaskCategory.IT, true, TaskStatus.PENDING, LocalDate.now().plusDays(3), itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1024, employees.get("EMP1024"), "Assign mentor to new backend developer", "[DEMO] Pair Aarav Sharma as onboarding buddy for Rahul Sharma", TaskCategory.MANAGER, true, TaskStatus.COMPLETED, LocalDate.now().minusDays(1), prodManager.getId(), "MANAGER", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1024, employees.get("EMP1024"), "Send Day-1 welcome pack to Rahul Sharma", "[DEMO] Welcome communication sent via demo email adapter", TaskCategory.COMMUNICATION, true, TaskStatus.COMPLETED, LocalDate.now().minusDays(2), hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1024, employees.get("EMP1024"), "Complete VPN & AWS staging access for EMP1024", "[DEMO] IT ticket open for VPN profile setup", TaskCategory.IT, true, TaskStatus.PENDING, LocalDate.now().plusDays(1), itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1025, employees.get("EMP1025"), "Schedule orientation for new employees", "[DEMO] Book Gurugram HQ orientation room for Dec cohort", TaskCategory.HR, true, TaskStatus.IN_PROGRESS, LocalDate.now().plusDays(2), hrManager.getId(), "HR_MANAGER", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1025, employees.get("EMP1025"), "Verify Tanya Gupta's education records", "[DEMO] HR verification of transcript and resume", TaskCategory.DOCUMENT, true, TaskStatus.PENDING, LocalDate.now().plusDays(3), hrManager.getId(), "HR_MANAGER", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1026, employees.get("EMP1026"), "Review Yash Arora's re-uploaded PAN scan", "[DEMO] Clear blurry scan flag or apply approved override", TaskCategory.DOCUMENT, true, TaskStatus.IN_PROGRESS, LocalDate.now().plusDays(2), hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1020, employees.get("EMP1020"), "Provision GitHub & Jira seats for Dev Malhotra", "[DEMO] Engineering developer toolchain access", TaskCategory.IT, true, TaskStatus.COMPLETED, LocalDate.now(), itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, onb1028, employees.get("EMP1028"), "Configure contractor NDA & billing profile", "[DEMO] Contract onboarding paperwork for Reyansh Saxena", TaskCategory.HR, true, TaskStatus.PENDING, LocalDate.now().plusDays(5), hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.OFFBOARDING, off1015, employees.get("EMP1015"), "Complete exit clearance for Vikram Sethi", "[DEMO] Coordinate final manager & asset sign-offs", TaskCategory.HR, true, TaskStatus.IN_PROGRESS, LocalDate.now().plusDays(2), hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.OFFBOARDING, off1015, employees.get("EMP1015"), "Sign off sales pipeline handover for Vikram Sethi", "[DEMO] Confirm client accounts reassigned", TaskCategory.MANAGER, true, TaskStatus.COMPLETED, LocalDate.now().minusDays(2), prodManager.getId(), "MANAGER", hrAdmin.getId());
        task(orgId, WorkflowType.OFFBOARDING, off1018, employees.get("EMP1018"), "Execute IT account deactivation after approval (EMP1018)", "[DEMO] Blocked until HR/IT approves deactivation", TaskCategory.IT, true, TaskStatus.PENDING, LocalDate.now().plusDays(4), itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.OFFBOARDING, off1022, employees.get("EMP1022"), "Issue experience & relieving letter after final approval", "[DEMO] Prepare final F&F payroll clearance letter", TaskCategory.HR, true, TaskStatus.PENDING, LocalDate.now().plusDays(6), hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.OFFBOARDING, off1022, employees.get("EMP1022"), "Revoke Salesforce & HubSpot seats for EMP1022", "[DEMO] Completed CRM license revocation", TaskCategory.IT, true, TaskStatus.COMPLETED, LocalDate.now().minusDays(1), itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, idOf(onbByCode.get("EMP1019")), employees.get("EMP1019"), "Confirm Figma Enterprise license for Simran Kaur", "[DEMO] Completed during onboarding", TaskCategory.IT, true, TaskStatus.COMPLETED, LocalDate.now().minusDays(18), itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
        task(orgId, WorkflowType.ONBOARDING, idOf(onbByCode.get("EMP1027")), employees.get("EMP1027"), "Deliver welcome swag kit to Ananya Kapoor", "[DEMO] Completed Gurugram desk welcome", TaskCategory.HR, false, TaskStatus.COMPLETED, LocalDate.now().minusDays(10), hrManager.getId(), "HR_MANAGER", hrAdmin.getId());
        task(orgId, WorkflowType.GENERAL, null, employees.get("EMP1003"), "Complete annual security awareness acknowledgment", "[DEMO] Self-service policy acknowledgement for Rohan Verma", TaskCategory.HR, false, TaskStatus.PENDING, LocalDate.now().plusDays(10), empUser.getId(), "EMPLOYEE", hrAdmin.getId());
    }

    private void seedApprovalsAndTickets(
            UUID orgId,
            User superAdmin,
            User hrAdmin,
            User hrManager,
            User itAdmin,
            Map<String, Employee> employees,
            Map<String, OnboardingWorkflow> onbByCode,
            Map<String, OffboardingWorkflow> offByCode
    ) {
        if (approvalRepository.findByOrganizationIdOrderByRequestedAtDesc(orgId).isEmpty()) {
            // 6 exact PENDING Approvals matching Section 8
            if (employees.get("EMP1025") != null) {
                saveApproval(orgId, ApprovalActionType.EMPLOYEE_STATUS_OVERRIDE, "EMPLOYEE", employees.get("EMP1025").getId(),
                        "ONBOARDING", idOf(onbByCode.get("EMP1025")), hrManager.getId(),
                        "[DEMO] Approve onboarding readiness & early Day-1 setup for Tanya Gupta (EMP1025)");
            }
            if (idOf(onbByCode.get("EMP1021")) != null) {
                saveApproval(orgId, ApprovalActionType.EXTERNAL_EMAIL_SEND, "ONBOARDING_WORKFLOW", idOf(onbByCode.get("EMP1021")),
                        "ONBOARDING", idOf(onbByCode.get("EMP1021")), itAdmin.getId(),
                        "[DEMO] Approve MacBook Pro 14 laptop allocation & welcome dispatch for Karan Mehta (EMP1021)");
            }
            if (employees.get("EMP1026") != null) {
                UUID doc1026Id = documentRepository.findByOrgAndEmployee(orgId, employees.get("EMP1026").getId())
                        .stream().findFirst().map(EmployeeDocument::getId).orElse(employees.get("EMP1026").getId());
                saveApproval(orgId, ApprovalActionType.DOCUMENT_STATUS_OVERRIDE, "EMPLOYEE_DOCUMENT", doc1026Id,
                        "ONBOARDING", idOf(onbByCode.get("EMP1026")), hrManager.getId(),
                        "[DEMO] Approve employee document verification override for Yash Arora (EMP1026)");
            }
            if (offIdOf(offByCode.get("EMP1015")) != null) {
                saveApproval(orgId, ApprovalActionType.OFFBOARDING_FINAL_CLEARANCE, "OFFBOARDING_WORKFLOW", offIdOf(offByCode.get("EMP1015")),
                        "OFFBOARDING", offIdOf(offByCode.get("EMP1015")), hrManager.getId(),
                        "[DEMO] Approve offboarding asset exception & workflow progression for Vikram Sethi (EMP1015)");
            }
            if (offIdOf(offByCode.get("EMP1018")) != null) {
                saveApproval(orgId, ApprovalActionType.OFFBOARDING_ACCOUNT_DEACTIVATION, "OFFBOARDING_WORKFLOW", offIdOf(offByCode.get("EMP1018")),
                        "OFFBOARDING", offIdOf(offByCode.get("EMP1018")), hrAdmin.getId(),
                        "[DEMO] Approve IT account deactivation & SSO revocation for Pooja Nair (EMP1018)");
            }
            if (offIdOf(offByCode.get("EMP1022")) != null) {
                saveApproval(orgId, ApprovalActionType.OFFBOARDING_FINAL_CLEARANCE, "OFFBOARDING_WORKFLOW", offIdOf(offByCode.get("EMP1022")),
                        "OFFBOARDING", offIdOf(offByCode.get("EMP1022")), hrAdmin.getId(),
                        "[DEMO] Approve final exit clearance & relieving letter for Rahul Bansal (EMP1022)");
            }

            if (employees.get("EMP1019") != null) {
                Approval approved = new Approval();
                approved.setOrganizationId(orgId);
                approved.setActionType(ApprovalActionType.DOCUMENT_STATUS_OVERRIDE);
                approved.setTargetEntityType("EMPLOYEE");
                approved.setTargetEntityId(employees.get("EMP1019").getId());
                approved.setWorkflowType("ONBOARDING");
                approved.setWorkflowId(idOf(onbByCode.get("EMP1019")));
                approved.setStatus(ApprovalStatus.APPROVED);
                approved.setRequestedBy(hrManager.getId());
                approved.setApprovingUserId(superAdmin.getId());
                approved.setReason("[DEMO] Historical verification approval for Simran Kaur (EMP1019)");
                approved.setDecisionNotes("[DEMO] Approved by HR Lead after visual review.");
                approved.setDecidedAt(Instant.now().minus(18, ChronoUnit.DAYS));
                approvalRepository.save(approved);
            }
        }

        seedTicket(orgId, employees.get("EMP1024"), "ONBOARDING", idOf(onbByCode.get("EMP1024")), "LAPTOP_ALLOCATION", "OPEN", "HIGH", "nexora-tkt-1024");
        seedTicket(orgId, employees.get("EMP1021"), "ONBOARDING", idOf(onbByCode.get("EMP1021")), "LAPTOP_ALLOCATION", "OPEN", "HIGH", "nexora-tkt-1021");
        seedTicket(orgId, employees.get("EMP1023"), "ONBOARDING", idOf(onbByCode.get("EMP1023")), "EMAIL_ACCOUNT", "IN_PROGRESS", "MEDIUM", "nexora-tkt-1023");
        seedTicket(orgId, employees.get("EMP1015"), "OFFBOARDING", offIdOf(offByCode.get("EMP1015")), "ASSET_RETURN", "OPEN", "HIGH", "nexora-tkt-1015");
        seedTicket(orgId, employees.get("EMP1018"), "OFFBOARDING", offIdOf(offByCode.get("EMP1018")), "ACCOUNT_DEACTIVATION", "AWAITING_APPROVAL", "HIGH", "nexora-tkt-1018");
    }

    private void seedAssetsAndEmails(UUID orgId, Map<String, Employee> employees) {
        Instant now = Instant.now();
        ensureAsset(orgId, "NX-LAP-201", "LAPTOP", "MacBook Pro 14 M3", "ASSIGNED", employees.get("EMP1001"), now, null);
        ensureAsset(orgId, "NX-LAP-202", "LAPTOP", "MacBook Pro 16 M3", "ASSIGNED", employees.get("EMP1005"), now, null);
        ensureAsset(orgId, "NX-LAP-203", "LAPTOP", "ThinkPad X1 Carbon", "RETURN_PENDING", employees.get("EMP1015"), now, null);
        ensureAsset(orgId, "NX-LAP-204", "LAPTOP", "MacBook Pro 14 M3", "AVAILABLE", null, now, null);
        ensureAsset(orgId, "NX-KEY-205", "SECURITY_KEY", "YubiKey 5C NFC", "AVAILABLE", employees.get("EMP1018"), now, now.minus(2, ChronoUnit.DAYS));

        seedEmail(orgId, "rahul.sharma@nexora.example", "WELCOME_EMAIL", "[DEMO] Welcome to Nexora Technologies!", "SENT_DEMO", null, "nexora-mail-1024");
        seedEmail(orgId, "dev.malhotra@nexora.example", "DOCUMENT_REMINDER", "[DEMO] Reminder: Upload Employment Agreement", "SENT_DEMO", null, "nexora-mail-1020");
        seedEmail(orgId, "nisha.verma@nexora.example", "ORIENTATION_INVITE", "[DEMO] Draft: Gurugram Orientation Schedule", "DRAFT", null, "nexora-mail-1023");
    }

    private void seedNotifications(UUID orgId, User hrAdmin, User hrManager, User itAdmin, User prodManager, User empUser) {
        List<String[]> hrNotifs = List.of(
                new String[]{"[DEMO] New onboarding workflow initiated", "Rahul Sharma (EMP1024) onboarding is now waiting on IT setup.", "INFO", "false", "/onboarding"},
                new String[]{"[DEMO] Document verification pending", "Rahul Sharma PAN card & Dev Malhotra agreement await review.", "WARNING", "false", "/documents"},
                new String[]{"[DEMO] IT provisioning request created", "IT Operations ticket opened for EMP1024 & EMP1021 laptops.", "INFO", "false", "/onboarding"},
                new String[]{"[DEMO] Approval request received", "6 pending approvals awaiting HR/IT decision in the Approval Queue.", "ACTION_REQUIRED", "false", "/approvals"},
                new String[]{"[DEMO] Employee onboarding completed", "Simran Kaur (EMP1019) completed 100% of onboarding tasks.", "INFO", "true", "/onboarding"},
                new String[]{"[DEMO] Asset return overdue", "Vikram Sethi (EMP1015) laptop return is overdue by 3 days.", "WARNING", "false", "/offboarding"},
                new String[]{"[DEMO] Agent execution failed", "IT Operations Agent simulated timeout on AWS SSO seat provisioning.", "WARNING", "false", "/agent-monitor"},
                new String[]{"[DEMO] Orientation scheduled", "Gurugram HQ Dec Cohort orientation invitation drafted.", "INFO", "true", "/tasks"},
                new String[]{"[DEMO] Offboarding approval required", "Pooja Nair (EMP1018) account deactivation awaits HR sign-off.", "ACTION_REQUIRED", "false", "/approvals"},
                new String[]{"[DEMO] Reject scan flagged by Document Agent", "Yash Arora (EMP1026) PAN scan flagged for human review.", "WARNING", "true", "/documents"},
                new String[]{"[DEMO] Exit clearance pending final approval", "Rahul Bansal (EMP1022) awaits final HR clearance.", "ACTION_REQUIRED", "false", "/offboarding"}
        );
        for (String[] n : hrNotifs) {
            ensureNotification(orgId, hrAdmin.getId(), n[0], n[1], n[2], Boolean.parseBoolean(n[3]), n[4]);
        }
        ensureNotification(orgId, itAdmin.getId(), "[DEMO] 2 Laptops Pending Allocation", "EMP1024 & EMP1021 awaiting MacBook Pro setup.", "INFO", false, "/tasks");
        ensureNotification(orgId, itAdmin.getId(), "[DEMO] Account Deactivation Queued", "Pooja Nair (EMP1018) deactivation requires approval first.", "ACTION_REQUIRED", false, "/approvals");
        ensureNotification(orgId, hrManager.getId(), "[DEMO] Orientation Cohort Tasks Due", "Verify Tanya Gupta education records & schedule orientation.", "INFO", false, "/tasks");
        ensureNotification(orgId, prodManager.getId(), "[DEMO] Manager Buddy Assigned", "Aarav Sharma paired with Rahul Sharma (EMP1024).", "INFO", true, "/onboarding");
        ensureNotification(orgId, empUser.getId(), "[DEMO] Security Policy Acknowledgement Due", "Please complete annual security awareness acknowledgment.", "INFO", false, "/tasks");
    }

    private void seedAiExecutionsAndCopilot(
            UUID orgId,
            User hrAdmin,
            User itAdmin,
            Map<String, Employee> employees,
            Map<String, OnboardingWorkflow> onbByCode,
            Map<String, OffboardingWorkflow> offByCode
    ) {
        if (executionRepository.findByOrganizationIdOrderByStartedAtDesc(orgId).stream()
                .noneMatch(e -> e.getOriginalRequest() != null && e.getOriginalRequest().startsWith("[DEMO"))) {
            Instant now = Instant.now();

            // Execution 1: AGT-2026-001 style full 9-step Supervisor execution
            AgentExecution e1 = saveExec(orgId, hrAdmin.getId(), "HR_SUPERVISOR_AGENT",
                    "[DEMO SIMULATED] AGT-2026-001: Onboard Rahul Sharma (EMP1024) as Backend Developer",
                    "{\"steps\":[\"Request received\",\"Supervisor Agent activated\",\"Onboarding Agent delegated\",\"Employee record checked\",\"Document Agent generated checklist\",\"IT Operations Agent created laptop request\",\"Communication Agent drafted welcome email\",\"Workflow updated\",\"Execution summary generated\"]}",
                    "Execution summary generated", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Onboarding workflow created (85% complete); document checklist & IT laptop request queued.", null,
                    now.minus(90, ChronoUnit.MINUTES), now.minus(89, ChronoUnit.MINUTES));
            addTool(orgId, e1.getId(), "HR_SUPERVISOR_AGENT", "hr-database-mcp", "get_employee", "{\"employeeCode\":\"EMP1024\",\"demo\":true}", "{\"found\":true}", ToolCallStatus.SUCCESS, "nx-tc-1", 85L, now.minus(90, ChronoUnit.MINUTES));
            addTool(orgId, e1.getId(), "DOCUMENT_AGENT", "document-mcp", "get_document_status", "{\"employeeCode\":\"EMP1024\",\"demo\":true}", "{\"verified\":[\"GOVERNMENT_ID\",\"OFFER_LETTER\"],\"pending\":[\"PAN\"]}", ToolCallStatus.SUCCESS, "nx-tc-2", 120L, now.minus(90, ChronoUnit.MINUTES));
            addTool(orgId, e1.getId(), "IT_OPERATIONS_AGENT", "it-operations-mcp", "request_laptop_allocation", "{\"employeeCode\":\"EMP1024\",\"demo\":true}", "{\"ticket\":\"OPEN\"}", ToolCallStatus.SUCCESS, "nx-tc-3", 210L, now.minus(89, ChronoUnit.MINUTES));
            addTool(orgId, e1.getId(), "COMMUNICATION_AGENT", "email-mcp", "create_email_draft", "{\"recipient\":\"rahul.sharma@nexora.example\",\"demo\":true}", "{\"status\":\"SENT_DEMO\"}", ToolCallStatus.SUCCESS, "nx-tc-4", 95L, now.minus(89, ChronoUnit.MINUTES));

            // 15 more varied executions covering all 7 agents & failure/timeout/pending-approval/running cases
            saveExecWithTool(orgId, hrAdmin.getId(), "DOCUMENT_AGENT", "[DEMO SIMULATED] Classify PAN card scan for Yash Arora (EMP1026)",
                    "Flagged unreadable scan for HR review", AgentExecutionStatus.FAILED,
                    null, "[DEMO SIMULATED] Document image quality below OCR threshold; flagged for human review without auto-rejection.",
                    "document-mcp", "classify_document", ToolCallStatus.FAILED, "nx-tc-5", 340L, now.minus(80, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "OFFBOARDING_AGENT", "[DEMO SIMULATED] Process exit & account deactivation approval for Pooja Nair (EMP1018)",
                    "Awaiting human approval", AgentExecutionStatus.AWAITING_APPROVAL,
                    "[DEMO SIMULATED] Manager & asset checks complete. SSO/email deactivation paused pending HR Admin approval.", null,
                    "it-operations-mcp", "request_account_deactivation", ToolCallStatus.BLOCKED_BY_APPROVAL, "nx-tc-6", 74L, now.minus(70, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, itAdmin.getId(), "IT_OPERATIONS_AGENT", "[DEMO SIMULATED] Provision AWS SSO seat for Karan Mehta (EMP1021)",
                    "Upstream IT ticketing timeout", AgentExecutionStatus.FAILED,
                    null, "[DEMO SIMULATED] Simulated IT provisioning failure (504 Gateway Timeout); retry ticket queued.",
                    "it-operations-mcp", "request_software_access", ToolCallStatus.TIMEOUT, "nx-tc-7", 5002L, now.minus(65, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "COMMUNICATION_AGENT", "[DEMO SIMULATED] Send employment agreement reminder to Dev Malhotra (EMP1020)",
                    "Reminder sent", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Reminder email logged via Demo Email Adapter.", null,
                    "email-mcp", "send_reminder", ToolCallStatus.SUCCESS, "nx-tc-8", 112L, now.minus(60, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "ONBOARDING_AGENT", "[DEMO SIMULATED] Finalize Simran Kaur (EMP1019) Day-1 onboarding checklist",
                    "Completed", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] All mandatory tasks and documents verified (100%).", null,
                    "hr-database-mcp", "get_onboarding_status", ToolCallStatus.SUCCESS, "nx-tc-9", 98L, now.minus(55, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "HR_KNOWLEDGE_AGENT", "[DEMO SIMULATED] Answer maternity & annual leave policy query",
                    "Policy citations returned", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Cited Nexora Annual & Sick Leave Policy (22 days annual leave, 26 weeks maternity).", null,
                    "hr-database-mcp", "search_employees", ToolCallStatus.SUCCESS, "nx-tc-10", 88L, now.minus(50, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "OFFBOARDING_AGENT", "[DEMO SIMULATED] Initiate offboarding checklist for Vikram Sethi (EMP1015)",
                    "Asset return pending", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Manager clearance signed off; laptop pickup task assigned to IT Operations.", null,
                    "task-management-mcp", "create_task", ToolCallStatus.SUCCESS, "nx-tc-11", 134L, now.minus(45, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "HR_SUPERVISOR_AGENT", "[DEMO SIMULATED] Summarize employees with incomplete onboarding",
                    "Summary returned", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Identified 8 active onboarding workflows across Engineering, IT, Finance, HR, and CS.", null,
                    "hr-database-mcp", "search_employees", ToolCallStatus.SUCCESS, "nx-tc-12", 142L, now.minus(40, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "IT_OPERATIONS_AGENT", "[DEMO SIMULATED] Allocate MacBook Pro 14 for Karan Mehta (EMP1021)",
                    "Laptop ticket created", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Hardware ticket created in IT queue.", null,
                    "it-operations-mcp", "request_laptop_allocation", ToolCallStatus.SUCCESS, "nx-tc-13", 160L, now.minus(35, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "DOCUMENT_AGENT", "[DEMO SIMULATED] Verify onboarding document set for Simran Kaur (EMP1019)",
                    "Verified", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Educational degree and bank details present and reviewed by HR.", null,
                    "document-mcp", "get_document_status", ToolCallStatus.SUCCESS, "nx-tc-14", 108L, now.minus(30, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "COMMUNICATION_AGENT", "[DEMO SIMULATED] Draft Gurugram HQ orientation calendar invite",
                    "Draft saved", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Orientation summary prepared (Google Calendar live sync not connected).", null,
                    "calendar-mcp", "check_calendar_availability", ToolCallStatus.SUCCESS, "nx-tc-15", 115L, now.minus(25, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "ONBOARDING_AGENT", "[DEMO SIMULATED] Track Tanya Gupta (EMP1025) approval gate",
                    "Awaiting approval", AgentExecutionStatus.AWAITING_APPROVAL,
                    "[DEMO SIMULATED] Waiting for HR Manager approval on early Day-1 readiness.", null,
                    "task-management-mcp", "get_pending_tasks", ToolCallStatus.SUCCESS, "nx-tc-16", 91L, now.minus(20, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "OFFBOARDING_AGENT", "[DEMO SIMULATED] Verify CRM license revocation for Rahul Bansal (EMP1022)",
                    "Awaiting final approval", AgentExecutionStatus.AWAITING_APPROVAL,
                    "[DEMO SIMULATED] Manager, asset, and IT steps cleared; final HR approval pending.", null,
                    "hr-database-mcp", "get_offboarding_status", ToolCallStatus.SUCCESS, "nx-tc-17", 105L, now.minus(15, ChronoUnit.MINUTES));
            saveExecWithTool(orgId, hrAdmin.getId(), "HR_KNOWLEDGE_AGENT", "[DEMO SIMULATED] Explain IT laptop return policy for exiting staff",
                    "Answered", AgentExecutionStatus.COMPLETED,
                    "[DEMO SIMULATED] Cited Nexora IT Asset Allocation & Return Policy.", null,
                    "hr-database-mcp", "get_employee", ToolCallStatus.SUCCESS, "nx-tc-18", 79L, now.minus(10, ChronoUnit.MINUTES));
            saveExec(orgId, hrAdmin.getId(), "HR_SUPERVISOR_AGENT", "[DEMO SIMULATED] Scan overdue onboarding & exit tasks",
                    "{\"steps\":[\"Fetch overdue tasks\",\"Prepare HR reminder digest\"]}",
                    "Scanning overdue queue", AgentExecutionStatus.RUNNING,
                    "[DEMO SIMULATED] Found 4 overdue tasks across HR, Document, and IT queues.", null,
                    now.minus(3, ChronoUnit.MINUTES), null);
        }

        if (chatSessionRepository.findByOrganizationIdAndUserIdOrderByLastMessageAtDesc(orgId, hrAdmin.getId()).stream()
                .noneMatch(s -> s.getTitle() != null && s.getTitle().startsWith("[DEMO]"))) {
            List<AgentExecution> execs = executionRepository.findByOrganizationIdOrderByStartedAtDesc(orgId);
            UUID execId = execs.isEmpty() ? null : execs.get(0).getId();

            createChat(orgId, hrAdmin.getId(), "[DEMO] Incomplete Onboarding Summary", Instant.now().minus(5, ChronoUnit.MINUTES),
                    "Show me employees whose onboarding is incomplete.",
                    "[DEMO] There are 8 incomplete onboarding workflows: Rahul Sharma (EMP1024 - 85%, IT setup pending), Karan Mehta (EMP1021 - 90%, laptop allocation pending), Yash Arora (EMP1026 - 75%, documents under review), Dev Malhotra (EMP1020 - 65%, documents pending), Tanya Gupta (EMP1025 - 45%, approval pending), Nisha Verma (EMP1023 - 30%, in progress), Reyansh Saxena (EMP1028 - 15%), and Ira Sen (EMP1029 - Draft).",
                    execId);
            createChat(orgId, hrAdmin.getId(), "[DEMO] IT Provisioning Queue", Instant.now().minus(25, ChronoUnit.MINUTES),
                    "Which employees are waiting for IT provisioning?",
                    "[DEMO] Currently, 3 employees are waiting for IT provisioning: Rahul Sharma (EMP1024 - VPN/AWS setup), Karan Mehta (EMP1021 - MacBook Pro 14 laptop allocation), and Nisha Verma (EMP1023 - corporate email provisioning).",
                    execId);
            createChat(orgId, hrAdmin.getId(), "[DEMO] Offboarding Activity Summary", Instant.now().minus(45, ChronoUnit.MINUTES),
                    "Summarize all offboarding activities.",
                    "[DEMO] There are 3 active offboarding workflows: Vikram Sethi (EMP1015) is waiting for asset return, Pooja Nair (EMP1018) is awaiting IT clearance & deactivation approval, and Rahul Bansal (EMP1022) is awaiting final HR approval.",
                    execId);
        }
    }

    private void seedAuditFeed(UUID orgId, User hrAdmin, User itAdmin, Map<String, Employee> employees) {
        if (auditLogRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId, PageRequest.of(0, 20)).stream()
                .anyMatch(a -> a.getDetailsJson() != null && a.getDetailsJson().contains("\"demo\":true"))) {
            return;
        }
        saveAudit(orgId, hrAdmin.getId(), "USER", "ONBOARDING_STARTED", "ONBOARDING_WORKFLOW", employees.get("EMP1001") != null ? employees.get("EMP1001").getId() : null, "{\"demo\":true,\"summary\":\"Aarav Sharma's onboarding workflow initiated\"}");
        saveAudit(orgId, itAdmin.getId(), "USER", "IT_PROVISIONING_CREATED", "IT_TICKET", employees.get("EMP1024") != null ? employees.get("EMP1024").getId() : null, "{\"demo\":true,\"summary\":\"IT provisioning request created for EMP1024\"}");
        saveAudit(orgId, hrAdmin.getId(), "USER", "DOCUMENT_VERIFIED", "EMPLOYEE_DOCUMENT", employees.get("EMP1024") != null ? employees.get("EMP1024").getId() : null, "{\"demo\":true,\"summary\":\"Priya Mehta approved document verification\"}");
        saveAudit(orgId, null, "AI_AGENT", "WELCOME_EMAIL_DRAFTED", "EMAIL_LOG", employees.get("EMP1024") != null ? employees.get("EMP1024").getId() : null, "{\"demo\":true,\"summary\":\"Welcome email drafted for a new employee\"}");
        saveAudit(orgId, hrAdmin.getId(), "USER", "TASK_ASSIGNED", "WORKFLOW_TASK", employees.get("EMP1015") != null ? employees.get("EMP1015").getId() : null, "{\"demo\":true,\"summary\":\"Exit clearance task assigned to IT Operations\"}");
        saveAudit(orgId, null, "AI_AGENT", "DOCUMENT_CLASSIFIED", "AGENT_EXECUTION", employees.get("EMP1026") != null ? employees.get("EMP1026").getId() : null, "{\"demo\":true,\"summary\":\"Document Agent completed document classification\"}");
    }

    private UUID idOf(OnboardingWorkflow wf) {
        return wf != null ? wf.getId() : null;
    }

    private UUID offIdOf(OffboardingWorkflow wf) {
        return wf != null ? wf.getId() : null;
    }

    private void task(UUID orgId, WorkflowType wfType, UUID wfId, Employee emp, String title, String desc, TaskCategory cat, boolean mandatory, TaskStatus status, LocalDate due, UUID assignee, String role, UUID assignedBy) {
        WorkflowTask t = new WorkflowTask();
        t.setOrganizationId(orgId);
        t.setWorkflowType(wfType);
        t.setWorkflowId(wfId);
        t.setEmployee(emp);
        t.setTitle(title);
        t.setDescription(desc);
        t.setCategory(cat);
        t.setMandatory(mandatory);
        t.setStatus(status);
        t.setDueDate(due);
        if (status == TaskStatus.COMPLETED) {
            t.setCompletedAt(Instant.now().minus(1, ChronoUnit.DAYS));
            t.setCompletedBy(assignee);
        }
        t = taskRepository.save(t);
        TaskAssignment a = new TaskAssignment();
        a.setOrganizationId(orgId);
        a.setTask(t);
        a.setAssigneeUserId(assignee);
        a.setAssigneeRole(role);
        a.setAssignedBy(assignedBy);
        taskAssignmentRepository.save(a);
    }

    private void saveApproval(UUID orgId, ApprovalActionType type, String entityType, UUID entityId, String wfType, UUID wfId, UUID requestedBy, String reason) {
        if (entityId == null) return;
        Approval a = new Approval();
        a.setOrganizationId(orgId);
        a.setActionType(type);
        a.setTargetEntityType(entityType);
        a.setTargetEntityId(entityId);
        a.setWorkflowType(wfType);
        a.setWorkflowId(wfId);
        a.setStatus(ApprovalStatus.PENDING);
        a.setRequestedBy(requestedBy);
        a.setReason(reason);
        a.setPayloadJson("{\"demo\":true,\"org\":\"nexora-demo\"}");
        a.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        approvalRepository.save(a);
    }

    private void seedTicket(UUID orgId, Employee emp, String wfType, UUID wfId, String ticketType, String status, String priority, String key) {
        if (emp == null || itTicketRepository.findByOrganizationIdAndIdempotencyKey(orgId, key).isPresent()) return;
        ItTicket t = new ItTicket();
        t.setOrganizationId(orgId);
        t.setEmployeeId(emp.getId());
        t.setWorkflowType(wfType);
        t.setWorkflowId(wfId);
        t.setTicketType(ticketType);
        t.setExternalRef("NX-IT-" + emp.getEmployeeCode());
        t.setStatus(status);
        t.setPriority(priority);
        t.setDetailsJson("{\"demo\":true}");
        t.setIdempotencyKey(key);
        itTicketRepository.save(t);
    }

    private void ensureAsset(UUID orgId, String tag, String type, String model, String status, Employee emp, Instant now, Instant returnedAt) {
        List<UUID> existing = jdbcTemplate.query("SELECT id FROM assets WHERE organization_id = ? AND asset_tag = ?",
                (rs, rowNum) -> UUID.fromString(rs.getString(1)), orgId, tag);
        UUID assetId;
        if (existing.isEmpty()) {
            assetId = UUID.randomUUID();
            Timestamp ts = Timestamp.from(now);
            jdbcTemplate.update("INSERT INTO assets (id, organization_id, asset_tag, asset_type, model, serial_number, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    assetId, orgId, tag, type, model, "SN-" + tag, status, ts, ts);
        } else {
            assetId = existing.get(0);
        }
        if (emp != null) {
            Integer cnt = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM asset_assignments WHERE organization_id = ? AND asset_id = ? AND employee_id = ?", Integer.class, orgId, assetId, emp.getId());
            if (cnt == null || cnt == 0) {
                jdbcTemplate.update("INSERT INTO asset_assignments (id, organization_id, asset_id, employee_id, assigned_at, returned_at, condition_notes) VALUES (?, ?, ?, ?, ?, ?, ?)",
                        UUID.randomUUID(), orgId, assetId, emp.getId(), Timestamp.from(now.minus(60, ChronoUnit.DAYS)), returnedAt != null ? Timestamp.from(returnedAt) : null, "[DEMO] Nexora asset assignment");
            }
        }
    }

    private void seedEmail(UUID orgId, String to, String template, String subject, String status, String error, String key) {
        if (emailLogRepository.findByOrganizationIdAndIdempotencyKey(orgId, key).isPresent()) return;
        EmailLog logEntry = new EmailLog();
        logEntry.setOrganizationId(orgId);
        logEntry.setRecipientEmail(to);
        logEntry.setTemplateName(template);
        logEntry.setSubject(subject);
        logEntry.setBodyPreview(subject + " — Nexora HR automation [DEMO]");
        logEntry.setStatus(status);
        logEntry.setProviderMode("MOCK_DEMO");
        logEntry.setErrorMessage(error);
        logEntry.setIdempotencyKey(key);
        emailLogRepository.save(logEntry);
    }

    private void ensureNotification(UUID orgId, UUID userId, String title, String msg, String severity, boolean isRead, String link) {
        Integer cnt = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM notifications WHERE organization_id = ? AND recipient_user_id = ? AND title = ?",
                Integer.class, orgId, userId, title);
        if (cnt != null && cnt > 0) return;
        jdbcTemplate.update("INSERT INTO notifications (id, organization_id, recipient_user_id, title, message, severity, is_read, link_url, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), orgId, userId, title, msg, severity, isRead, link, Timestamp.from(Instant.now()));
    }

    private AgentExecution saveExec(UUID orgId, UUID userId, String agent, String req, String plan, String step, AgentExecutionStatus status, String summary, String err, Instant start, Instant end) {
        AgentExecution ex = new AgentExecution();
        ex.setOrganizationId(orgId);
        ex.setInitiatedByUserId(userId);
        ex.setAgentName(agent);
        ex.setOriginalRequest(req);
        ex.setExecutionPlanJson(plan);
        ex.setCurrentStep(step);
        ex.setStatus(status);
        ex.setSummary(summary);
        ex.setErrorMessage(err);
        ex.setStartedAt(start);
        ex.setCompletedAt(end);
        return executionRepository.save(ex);
    }

    private void saveExecWithTool(UUID orgId, UUID userId, String agent, String req, String step, AgentExecutionStatus status, String summary, String err, String mcp, String tool, ToolCallStatus toolStatus, String key, long ms, Instant start) {
        AgentExecution ex = saveExec(orgId, userId, agent, req, "{\"steps\":[\"" + step + "\"]}", step, status, summary, err, start, status == AgentExecutionStatus.AWAITING_APPROVAL ? null : start.plusMillis(ms));
        addTool(orgId, ex.getId(), agent, mcp, tool, "{\"demo\":true}", "{\"status\":\"" + toolStatus.name() + "\"}", toolStatus, key, ms, start);
    }

    private void addTool(UUID orgId, UUID execId, String agent, String mcp, String tool, String args, String res, ToolCallStatus status, String key, long ms, Instant at) {
        AgentToolCall c = new AgentToolCall();
        c.setOrganizationId(orgId);
        c.setExecutionId(execId);
        c.setAgentName(agent);
        c.setMcpServer(mcp);
        c.setToolName(tool);
        c.setArgumentsRedactedJson(args);
        c.setResultSummaryJson(res);
        c.setStatus(status);
        c.setIdempotencyKey(key);
        c.setDurationMs(ms);
        c.setCalledAt(at);
        toolCallRepository.save(c);
    }

    private void createChat(UUID orgId, UUID userId, String title, Instant at, String userText, String aiText, UUID execId) {
        ChatSession s = new ChatSession();
        s.setOrganizationId(orgId);
        s.setUserId(userId);
        s.setTitle(title);
        s.setLastMessageAt(at);
        s = chatSessionRepository.save(s);

        ChatMessage u = new ChatMessage();
        u.setOrganizationId(orgId);
        u.setSessionId(s.getId());
        u.setSenderRole("USER");
        u.setContent(userText);
        chatMessageRepository.save(u);

        ChatMessage a = new ChatMessage();
        a.setOrganizationId(orgId);
        a.setSessionId(s.getId());
        a.setSenderRole("ASSISTANT");
        a.setContent(aiText);
        a.setExecutionId(execId);
        a.setMetadataJson("{\"demo\":true}");
        chatMessageRepository.save(a);
    }

    private void saveAudit(UUID orgId, UUID actorId, String actorType, String action, String entityType, UUID entityId, String details) {
        AuditLog log = new AuditLog();
        log.setOrganizationId(orgId);
        log.setActorUserId(actorId);
        log.setActorType(actorType);
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetailsJson(details);
        auditLogRepository.save(log);
    }
}
