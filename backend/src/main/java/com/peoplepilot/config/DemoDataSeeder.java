package com.peoplepilot.config;

import com.peoplepilot.ai.memory.ChatMessage;
import com.peoplepilot.ai.memory.ChatMessageRepository;
import com.peoplepilot.ai.memory.ChatSession;
import com.peoplepilot.ai.memory.ChatSessionRepository;
import com.peoplepilot.ai.memory.HrKnowledgeDocument;
import com.peoplepilot.ai.memory.HrKnowledgeDocumentRepository;
import com.peoplepilot.ai.orchestrator.*;
import com.peoplepilot.approvals.*;
import com.peoplepilot.department.Department;
import com.peoplepilot.department.DepartmentRepository;
import com.peoplepilot.documents.*;
import com.peoplepilot.employee.Employee;
import com.peoplepilot.employee.EmployeeLifecycleStatus;
import com.peoplepilot.employee.EmployeeRepository;
import com.peoplepilot.employee.EmploymentType;
import com.peoplepilot.integrations.*;
import com.peoplepilot.offboarding.OffboardingStatus;
import com.peoplepilot.offboarding.OffboardingWorkflow;
import com.peoplepilot.offboarding.OffboardingWorkflowRepository;
import com.peoplepilot.onboarding.OnboardingStatus;
import com.peoplepilot.onboarding.OnboardingWorkflow;
import com.peoplepilot.onboarding.OnboardingWorkflowRepository;
import com.peoplepilot.tasks.*;
import com.peoplepilot.user.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Idempotent [DEMO] data seeder guarded strictly by `peoplepilot.seed.demo-enabled=true`.
 * Disabled by default in application.yml and test profile; active only in demo/local-dev environments.
 */
@Component
@ConditionalOnProperty(name = "peoplepilot.seed.demo-enabled", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final OrganizationRepository organizationRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final HrKnowledgeDocumentRepository knowledgeRepository;
    private final IntegrationConfigRepository integrationRepository;
    private final OnboardingWorkflowRepository onboardingRepository;
    private final OffboardingWorkflowRepository offboardingRepository;
    private final ApprovalRepository approvalRepository;
    private final EmployeeDocumentRepository documentRepository;
    private final DocumentStorageProvider storageProvider;
    private final ItProvisioningAdapter itProvisioningAdapter;
    private final AgentExecutionRepository agentExecutionRepository;
    private final ChatSessionRepository chatSessionRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final DemoDatasetHelper helper;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(
            OrganizationRepository organizationRepository,
            RoleRepository roleRepository,
            UserRepository userRepository,
            DepartmentRepository departmentRepository,
            EmployeeRepository employeeRepository,
            HrKnowledgeDocumentRepository knowledgeRepository,
            IntegrationConfigRepository integrationRepository,
            OnboardingWorkflowRepository onboardingRepository,
            OffboardingWorkflowRepository offboardingRepository,
            ApprovalRepository approvalRepository,
            EmployeeDocumentRepository documentRepository,
            DocumentStorageProvider storageProvider,
            ItProvisioningAdapter itProvisioningAdapter,
            AgentExecutionRepository agentExecutionRepository,
            ChatSessionRepository chatSessionRepository,
            ChatMessageRepository chatMessageRepository,
            DemoDatasetHelper helper,
            PasswordEncoder passwordEncoder
    ) {
        this.organizationRepository = organizationRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.knowledgeRepository = knowledgeRepository;
        this.integrationRepository = integrationRepository;
        this.onboardingRepository = onboardingRepository;
        this.offboardingRepository = offboardingRepository;
        this.approvalRepository = approvalRepository;
        this.documentRepository = documentRepository;
        this.storageProvider = storageProvider;
        this.itProvisioningAdapter = itProvisioningAdapter;
        this.agentExecutionRepository = agentExecutionRepository;
        this.chatSessionRepository = chatSessionRepository;
        this.chatMessageRepository = chatMessageRepository;
        this.helper = helper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Organization loadedOrg = organizationRepository.findBySlug("acme-demo")
                .orElseGet(this::createDemoOrganization);
        if (!"Acme Technologies [DEMO]".equals(loadedOrg.getName())) {
            loadedOrg.setName("Acme Technologies [DEMO]");
            loadedOrg = organizationRepository.save(loadedOrg);
        }
        final Organization acme = loadedOrg;
        final UUID orgId = acme.getId();

        String encodedDemoPass = passwordEncoder.encode("DemoPass123!");
        User superAdmin = findOrCreateUser(acme, "super.admin@acme-demo.peoplepilot.ai", "Aarav Mehta", encodedDemoPass, RoleName.SUPER_ADMIN);
        User hrAdmin = findOrCreateUser(acme, "hr.admin@acme-demo.peoplepilot.ai", "Priya Nair", encodedDemoPass, RoleName.HR_ADMIN);
        User hrManager = findOrCreateUser(acme, "hr.manager@acme-demo.peoplepilot.ai", "Neha Kapoor", encodedDemoPass, RoleName.HR_MANAGER);
        User itAdmin = findOrCreateUser(acme, "it.admin@acme-demo.peoplepilot.ai", "Vikram Rao", encodedDemoPass, RoleName.IT_ADMIN);
        User engManager = findOrCreateUser(acme, "eng.manager@acme-demo.peoplepilot.ai", "Rohan Kulkarni", encodedDemoPass, RoleName.MANAGER);
        User prodManager = findOrCreateUser(acme, "product.manager@acme-demo.peoplepilot.ai", "Aditi Desai", encodedDemoPass, RoleName.MANAGER);
        User empUser = findOrCreateUser(acme, "employee@acme-demo.peoplepilot.ai", "Ananya Verma", encodedDemoPass, RoleName.EMPLOYEE);
        User kavyaUser = findOrCreateUser(acme, "kavya.menon@acme-demo.peoplepilot.ai", "Kavya Menon", encodedDemoPass, RoleName.EMPLOYEE);

        Department eng = findOrCreateDept(acme, "Engineering", "ENG", "[DEMO] Core product & platform engineering", engManager);
        Department hr = findOrCreateDept(acme, "People Operations", "HR", "[DEMO] Human resources & talent operations", hrAdmin);
        Department it = findOrCreateDept(acme, "IT & Security", "IT", "[DEMO] Infrastructure, endpoints, and identity", itAdmin);
        Department product = findOrCreateDept(acme, "Product & Design", "PROD", "[DEMO] Product strategy and UX design", prodManager);
        Department cs = findOrCreateDept(acme, "Customer Success", "CS", "[DEMO] Enterprise onboarding and retention", hrManager);

        Map<String, Employee> employees = new LinkedHashMap<>();
        Employee hrHead = findOrCreateEmployee(acme, hrAdmin, "EMP-101", "Priya Nair", "priya.nair@acme-demo.peoplepilot.ai",
                hr, "Head of People Operations", null, LocalDate.now().minusYears(3), EmploymentType.FULL_TIME, "Bengaluru", EmployeeLifecycleStatus.ACTIVE);
        Employee mgrEmp = findOrCreateEmployee(acme, engManager, "EMP-100", "Rohan Kulkarni", "rohan.kulkarni@acme-demo.peoplepilot.ai",
                eng, "Engineering Manager", hrHead, LocalDate.now().minusYears(2), EmploymentType.FULL_TIME, "Bengaluru", EmployeeLifecycleStatus.ACTIVE);
        Employee prodMgrEmp = findOrCreateEmployee(acme, prodManager, "EMP-122", "Aditi Desai", "aditi.desai@acme-demo.peoplepilot.ai",
                product, "Director of Product", hrHead, LocalDate.now().minusYears(2), EmploymentType.FULL_TIME, "Mumbai", EmployeeLifecycleStatus.ACTIVE);

        employees.put("EMP-100", mgrEmp);
        employees.put("EMP-101", hrHead);
        employees.put("EMP-122", prodMgrEmp);
        employees.put("EMP-102", findOrCreateEmployee(acme, itAdmin, "EMP-102", "Vikram Rao", "vikram.rao@acme-demo.peoplepilot.ai",
                it, "IT Operations Lead", hrHead, LocalDate.now().minusMonths(18), EmploymentType.FULL_TIME, "Hyderabad", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP-103", findOrCreateEmployee(acme, empUser, "EMP-103", "Ananya Verma", "employee@acme-demo.peoplepilot.ai",
                eng, "Senior Frontend Engineer", mgrEmp, LocalDate.now().minusMonths(8), EmploymentType.FULL_TIME, "Remote - India", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP-104", findOrCreateEmployee(acme, hrManager, "EMP-104", "Neha Kapoor", "neha.kapoor@acme-demo.peoplepilot.ai",
                hr, "HR Business Partner", hrHead, LocalDate.now().minusMonths(10), EmploymentType.FULL_TIME, "Mumbai", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP-105", findOrCreateEmployee(acme, null, "EMP-105", "Rahul Sharma", "rahul.sharma@acme-demo.peoplepilot.ai",
                eng, "Backend Developer", mgrEmp, LocalDate.now().plusDays(14), EmploymentType.FULL_TIME, "Bengaluru", EmployeeLifecycleStatus.PRE_ONBOARDING));
        employees.put("EMP-106", findOrCreateEmployee(acme, null, "EMP-106", "Siddharth Joshi", "siddharth.joshi@acme-demo.peoplepilot.ai",
                product, "Product Designer", prodMgrEmp, LocalDate.now().plusDays(5), EmploymentType.FULL_TIME, "Pune", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP-107", findOrCreateEmployee(acme, null, "EMP-107", "Meera Iyer", "meera.iyer@acme-demo.peoplepilot.ai",
                eng, "Senior QA Engineer", mgrEmp, LocalDate.now().minusYears(1), EmploymentType.FULL_TIME, "Bengaluru", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP-108", findOrCreateEmployee(acme, kavyaUser, "EMP-108", "Kavya Menon", "kavya.menon@acme-demo.peoplepilot.ai",
                cs, "Solutions Architect", hrHead, LocalDate.now().plusDays(3), EmploymentType.FULL_TIME, "Mumbai", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP-109", findOrCreateEmployee(acme, null, "EMP-109", "Devansh Gupta", "devansh.gupta@acme-demo.peoplepilot.ai",
                eng, "Site Reliability Engineer", mgrEmp, LocalDate.now().minusDays(21), EmploymentType.FULL_TIME, "Bengaluru", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP-110", findOrCreateEmployee(acme, null, "EMP-110", "Sanya Malhotra", "sanya.malhotra@acme-demo.peoplepilot.ai",
                product, "UX Researcher", prodMgrEmp, LocalDate.now().minusMonths(14), EmploymentType.FULL_TIME, "Remote - India", EmployeeLifecycleStatus.EXITED));
        employees.put("EMP-111", findOrCreateEmployee(acme, null, "EMP-111", "Arjun Deshmukh", "arjun.deshmukh@acme-demo.peoplepilot.ai",
                cs, "Customer Onboarding Lead", hrHead, LocalDate.now().minusMonths(11), EmploymentType.FULL_TIME, "Pune", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP-112", findOrCreateEmployee(acme, null, "EMP-112", "Karthik Subramanian", "karthik.subramanian@acme-demo.peoplepilot.ai",
                eng, "Platform Engineer", mgrEmp, LocalDate.now().plusDays(10), EmploymentType.FULL_TIME, "Chennai", EmployeeLifecycleStatus.PRE_ONBOARDING));
        employees.put("EMP-113", findOrCreateEmployee(acme, null, "EMP-113", "Ishita Chatterjee", "ishita.chatterjee@acme-demo.peoplepilot.ai",
                product, "Design Systems Lead", prodMgrEmp, LocalDate.now().plusDays(4), EmploymentType.FULL_TIME, "Kolkata", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP-114", findOrCreateEmployee(acme, null, "EMP-114", "Tanvi Kulkarni", "tanvi.kulkarni@acme-demo.peoplepilot.ai",
                it, "Cloud Security Analyst", hrHead, LocalDate.now().plusDays(2), EmploymentType.FULL_TIME, "Bengaluru", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP-115", findOrCreateEmployee(acme, null, "EMP-115", "Aditya Nair", "aditya.nair@acme-demo.peoplepilot.ai",
                cs, "Enterprise TAM", hrHead, LocalDate.now().plusDays(1), EmploymentType.CONTRACT, "Delhi NCR", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP-116", findOrCreateEmployee(acme, null, "EMP-116", "Nikhil Bansal", "nikhil.bansal@acme-demo.peoplepilot.ai",
                eng, "Data Engineer", mgrEmp, LocalDate.now().minusDays(2), EmploymentType.FULL_TIME, "Gurugram", EmployeeLifecycleStatus.CANCELLED));
        employees.put("EMP-117", findOrCreateEmployee(acme, null, "EMP-117", "Riya Sen", "riya.sen@acme-demo.peoplepilot.ai",
                cs, "Implementation Specialist", hrHead, LocalDate.now().minusMonths(16), EmploymentType.FULL_TIME, "Mumbai", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP-118", findOrCreateEmployee(acme, null, "EMP-118", "Pranav Verma", "pranav.verma@acme-demo.peoplepilot.ai",
                eng, "Staff Backend Engineer", mgrEmp, LocalDate.now().minusYears(2), EmploymentType.FULL_TIME, "Bengaluru", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP-119", findOrCreateEmployee(acme, null, "EMP-119", "Shreya Tiwari", "shreya.tiwari@acme-demo.peoplepilot.ai",
                product, "Senior Product Manager", prodMgrEmp, LocalDate.now().minusMonths(19), EmploymentType.FULL_TIME, "Pune", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP-120", findOrCreateEmployee(acme, null, "EMP-120", "Varun Khanna", "varun.khanna@acme-demo.peoplepilot.ai",
                it, "Systems Administrator", hrHead, LocalDate.now().minusMonths(22), EmploymentType.FULL_TIME, "Hyderabad", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP-121", findOrCreateEmployee(acme, null, "EMP-121", "Pooja Hegde", "pooja.hegde@acme-demo.peoplepilot.ai",
                hr, "Talent Acquisition Lead", hrHead, LocalDate.now().minusMonths(24), EmploymentType.FULL_TIME, "Bengaluru", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP-123", findOrCreateEmployee(acme, null, "EMP-123", "Gaurav Nair", "gaurav.nair@acme-demo.peoplepilot.ai",
                null, "Backend Intern", null, LocalDate.now().plusDays(1), EmploymentType.INTERN, null, EmployeeLifecycleStatus.PRE_ONBOARDING));
        employees.put("EMP-124", findOrCreateEmployee(acme, null, "EMP-124", "Sneha Patil", "sneha.patil@acme-demo.peoplepilot.ai",
                eng, "Junior Frontend Intern", mgrEmp, LocalDate.now().plusDays(21), EmploymentType.INTERN, "Pune", EmployeeLifecycleStatus.PRE_ONBOARDING));
        employees.put("EMP-125", findOrCreateEmployee(acme, null, "EMP-125", "Tarun Verma", "tarun.verma@acme-demo.peoplepilot.ai",
                cs, "Account Executive", hrHead, LocalDate.now().minusMonths(15), EmploymentType.FULL_TIME, "Delhi NCR", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP-126", findOrCreateEmployee(acme, null, "EMP-126", "Deepika Rao", "deepika.rao@acme-demo.peoplepilot.ai",
                product, "Content Strategist", prodMgrEmp, LocalDate.now().minusMonths(9), EmploymentType.FULL_TIME, "Remote - India", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP-127", findOrCreateEmployee(acme, null, "EMP-127", "Niharika Bose", "niharika.bose@acme-demo.peoplepilot.ai",
                null, "HR Consultant", null, LocalDate.now().plusDays(30), EmploymentType.PART_TIME, null, EmployeeLifecycleStatus.PRE_ONBOARDING));

        seedDemoKnowledge(acme);
        seedDemoIntegrations(acme);
        seedBaselineWorkflowsAndAi(orgId, superAdmin, hrAdmin, hrManager, itAdmin, engManager, mgrEmp, employees);

        helper.seedOnboardingCatalog(orgId, hrAdmin, hrManager, itAdmin, engManager, employees);
        helper.seedOffboardingCatalog(orgId, superAdmin, hrAdmin, itAdmin, engManager, mgrEmp, employees);
        helper.seedDocumentsCatalog(orgId, hrAdmin, hrManager, employees);
        helper.seedApprovalsAndItTickets(orgId, superAdmin, hrAdmin, hrManager, itAdmin, employees);
        helper.seedAssetsAndAssignments(orgId, employees);
        helper.seedNotificationsAndEmails(orgId, hrAdmin, itAdmin, engManager, empUser);
        helper.seedAllSevenAgentsAndCopilot(orgId, hrAdmin, itAdmin, employees);
        helper.seedAuditLogs(orgId, hrAdmin, itAdmin, employees);

        log.info("[DEMO SEED] Verified row counts across all 24 tables: {}", helper.collectAll24TableCounts());
    }

    private Organization createDemoOrganization() {
        log.info("[DEMO SEED] Initializing Acme Technologies [DEMO] workspace");
        Organization acme = new Organization();
        acme.setName("Acme Technologies [DEMO]");
        acme.setSlug("acme-demo");
        acme.setActive(true);
        return organizationRepository.save(acme);
    }

    private void seedBaselineWorkflowsAndAi(
            UUID orgId,
            User superAdmin,
            User hrAdmin,
            User hrManager,
            User itAdmin,
            User engManager,
            Employee mgrEmp,
            Map<String, Employee> employees
    ) {
        Employee emp103 = employees.get("EMP-103");
        Employee emp105 = employees.get("EMP-105");
        Employee emp106 = employees.get("EMP-106");
        Employee emp107 = employees.get("EMP-107");
        Employee emp108 = employees.get("EMP-108");
        Employee emp109 = employees.get("EMP-109");
        Employee emp110 = employees.get("EMP-110");

        if (onboardingRepository.findAllByOrganizationId(orgId).isEmpty()) {
            OnboardingWorkflow activeWf = new OnboardingWorkflow();
            activeWf.setOrganizationId(orgId);
            activeWf.setEmployee(emp106);
            activeWf.setStatus(OnboardingStatus.IN_PROGRESS);
            activeWf.setInitiatedBy(hrAdmin.getId());
            activeWf.setTargetJoiningDate(emp106.getJoiningDate());
            activeWf.setProgressPercent(50);
            activeWf.setStartedAt(Instant.now().minus(2, ChronoUnit.DAYS));
            activeWf = onboardingRepository.save(activeWf);

            helper.createTask(orgId, WorkflowType.ONBOARDING, activeWf.getId(), emp106,
                    "[DEMO] Verify Signed Offer Letter & ID", "Review onboarding documents for Siddharth Joshi",
                    TaskCategory.DOCUMENT, true, TaskStatus.COMPLETED, LocalDate.now().minusDays(1),
                    hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
            helper.createTask(orgId, WorkflowType.ONBOARDING, activeWf.getId(), emp106,
                    "[DEMO] Send Day-1 Welcome Email", "Deliver onboarding welcome pack & schedule overview",
                    TaskCategory.COMMUNICATION, true, TaskStatus.COMPLETED, LocalDate.now(),
                    hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
            helper.createTask(orgId, WorkflowType.ONBOARDING, activeWf.getId(), emp106,
                    "[DEMO] Provision MacBook Pro & Corporate Email", "Allocate laptop and create @acme-demo workspace account",
                    TaskCategory.IT, true, TaskStatus.PENDING, LocalDate.now().plusDays(3),
                    itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
            helper.createTask(orgId, WorkflowType.ONBOARDING, activeWf.getId(), emp106,
                    "[DEMO] Schedule Design Team Orientation", "Coordinate Week-1 orientation calendar invite",
                    TaskCategory.HR, true, TaskStatus.PENDING, LocalDate.now().plusDays(4),
                    hrManager.getId(), "HR_MANAGER", hrAdmin.getId());

            itProvisioningAdapter.createTicketIdempotent(
                    orgId, emp106.getId(), "ONBOARDING", activeWf.getId(),
                    "LAPTOP_AND_EMAIL_PROVISIONING",
                    "{\"demo\":true,\"employeeCode\":\"EMP-106\",\"hardware\":\"MacBook Pro 14\"}",
                    null, "demo-onb-ticket-" + activeWf.getId());
        }

        if (offboardingRepository.findAllByOrganizationId(orgId).isEmpty()) {
            OffboardingWorkflow off = new OffboardingWorkflow();
            off.setOrganizationId(orgId);
            off.setEmployee(emp107);
            off.setStatus(OffboardingStatus.IT_CLEARANCE_PENDING);
            off.setExitType("RESIGNATION");
            off.setExitReason("[DEMO] Relocating to another city");
            off.setResignationDate(LocalDate.now().minusDays(14));
            off.setLastWorkingDay(LocalDate.now().plusDays(4));
            off.setReportingManagerId(mgrEmp.getId());
            off.setInitiatedBy(hrAdmin.getId());
            off.setProgressPercent(50);
            off.setManagerCleared(true);
            off.setAssetReturned(true);
            off.setItCleared(false);
            off.setHrCleared(false);
            off.setStartedAt(Instant.now().minus(5, ChronoUnit.DAYS));
            off = offboardingRepository.save(off);

            helper.createTask(orgId, WorkflowType.OFFBOARDING, off.getId(), emp107,
                    "[DEMO] Complete QA Handover & Runbooks", "Confirm knowledge transfer with Engineering Manager",
                    TaskCategory.MANAGER, true, TaskStatus.COMPLETED, LocalDate.now().minusDays(3),
                    engManager.getId(), "MANAGER", hrAdmin.getId());
            helper.createTask(orgId, WorkflowType.OFFBOARDING, off.getId(), emp107,
                    "[DEMO] Verify Corporate Laptop & Badge Return", "Log returned hardware serial number in IT inventory",
                    TaskCategory.IT, true, TaskStatus.COMPLETED, LocalDate.now().minusDays(2),
                    itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());
            helper.createTask(orgId, WorkflowType.OFFBOARDING, off.getId(), emp107,
                    "[DEMO] Conduct Exit Interview & Feedback Notes", "Overdue HR exit interview summary for Meera Iyer",
                    TaskCategory.HR, true, TaskStatus.PENDING, LocalDate.now().minusDays(1),
                    hrAdmin.getId(), "HR_ADMIN", hrAdmin.getId());
            helper.createTask(orgId, WorkflowType.OFFBOARDING, off.getId(), emp107,
                    "[DEMO] Revoke SSO & Cloud Access", "Execute deactivation after HR approval gate passes",
                    TaskCategory.IT, true, TaskStatus.PENDING, LocalDate.now().plusDays(2),
                    itAdmin.getId(), "IT_ADMIN", hrAdmin.getId());

            itProvisioningAdapter.createTicketIdempotent(
                    orgId, emp107.getId(), "OFFBOARDING", off.getId(), "ASSET_RETURN",
                    "{\"demo\":true,\"employeeCode\":\"EMP-107\",\"asset\":\"ThinkPad X1 Carbon\"}",
                    null, "demo-off-asset-" + off.getId());

            Approval deact = new Approval();
            deact.setOrganizationId(orgId);
            deact.setActionType(ApprovalActionType.OFFBOARDING_ACCOUNT_DEACTIVATION);
            deact.setTargetEntityType("OFFBOARDING_WORKFLOW");
            deact.setTargetEntityId(off.getId());
            deact.setWorkflowType("OFFBOARDING");
            deact.setWorkflowId(off.getId());
            deact.setStatus(ApprovalStatus.PENDING);
            deact.setRequestedBy(hrAdmin.getId());
            deact.setReason("[DEMO] Approve IT account & SSO revocation for Meera Iyer (EMP-107)");
            deact.setPayloadJson("{\"demo\":true,\"employeeCode\":\"EMP-107\",\"revokeSystems\":[\"SSO\",\"Email\",\"GitHub\"]}");
            deact.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
            deact = approvalRepository.save(deact);

            Approval finalApp = new Approval();
            finalApp.setOrganizationId(orgId);
            finalApp.setActionType(ApprovalActionType.OFFBOARDING_FINAL_CLEARANCE);
            finalApp.setTargetEntityType("OFFBOARDING_WORKFLOW");
            finalApp.setTargetEntityId(off.getId());
            finalApp.setWorkflowType("OFFBOARDING");
            finalApp.setWorkflowId(off.getId());
            finalApp.setStatus(ApprovalStatus.PENDING);
            finalApp.setRequestedBy(hrAdmin.getId());
            finalApp.setReason("[DEMO] Approve final offboarding clearance for Meera Iyer (EMP-107)");
            finalApp.setPayloadJson("{\"demo\":true,\"employeeCode\":\"EMP-107\"}");
            finalApp.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
            approvalRepository.save(finalApp);

            itProvisioningAdapter.createTicketIdempotent(
                    orgId, emp107.getId(), "OFFBOARDING", off.getId(), "ACCOUNT_DEACTIVATION",
                    "{\"demo\":true,\"employeeCode\":\"EMP-107\",\"awaitingApprovalId\":\"" + deact.getId() + "\"}",
                    deact.getId(), "demo-off-deact-" + off.getId());
        }

        if (documentRepository.findAllByOrganizationId(orgId).isEmpty()) {
            savePdfDoc(orgId, emp103, DocumentType.GOVERNMENT_ID, "ananya-verma-gov-id.pdf",
                    DocumentStatus.VERIFIED, hrAdmin.getId(), "[DEMO] Verified by HR visual check (not automated legal verification)");
            savePdfDoc(orgId, emp106, DocumentType.OFFER_LETTER, "siddharth-joshi-offer-letter.pdf",
                    DocumentStatus.UPLOADED, null, "[DEMO] Signed offer letter uploaded; awaiting HR verification");
            savePdfDoc(orgId, emp108, DocumentType.TAX_FORM, "kavya-menon-tax-declaration.pdf",
                    DocumentStatus.UNDER_REVIEW, null, "[DEMO] Tax withholding declaration under HR review; Government ID still missing");
            savePdfDoc(orgId, emp109, DocumentType.BANK_DETAILS, "devansh-gupta-direct-deposit.pdf",
                    DocumentStatus.VERIFIED, hrAdmin.getId(), "[DEMO] Verified payroll bank account mandate");
        }

        if (agentExecutionRepository.findByOrganizationIdOrderByStartedAtDesc(orgId).isEmpty()) {
            Instant now = Instant.now();
            AgentExecution sup = new AgentExecution();
            sup.setOrganizationId(orgId);
            sup.setInitiatedByUserId(hrAdmin.getId());
            sup.setAgentName("HR_SUPERVISOR_AGENT");
            sup.setOriginalRequest("[DEMO] Prepare onboarding checklist and IT laptop request for Siddharth Joshi (EMP-106)");
            sup.setExecutionPlanJson("{\"steps\":[\"Validate employee profile\",\"Check uploaded documents\",\"Create IT laptop ticket\"]}");
            sup.setCurrentStep("Completed onboarding delegation");
            sup.setStatus(AgentExecutionStatus.COMPLETED);
            sup.setSummary("[DEMO] Onboarding workflow In Progress (50%). Offer letter uploaded; MacBook Pro 14 ticket queued for IT.");
            sup.setStartedAt(now.minus(25, ChronoUnit.MINUTES));
            sup.setCompletedAt(now.minus(24, ChronoUnit.MINUTES));
            sup = agentExecutionRepository.save(sup);

            helper.createToolCall(orgId, sup.getId(), "ONBOARDING_AGENT", "hr-database-mcp", "get_onboarding_status",
                    "{\"employeeId\":\"" + emp106.getId() + "\"}", "{\"status\":\"IN_PROGRESS\",\"progressPercent\":50}",
                    ToolCallStatus.SUCCESS, "demo-tc-1", 118L, now.minus(25, ChronoUnit.MINUTES));
            helper.createToolCall(orgId, sup.getId(), "DOCUMENT_AGENT", "document-mcp", "get_document_status",
                    "{\"employeeId\":\"" + emp106.getId() + "\"}", "{\"uploaded\":[\"OFFER_LETTER\"],\"missing\":[\"GOVERNMENT_ID\",\"TAX_FORM\"]}",
                    ToolCallStatus.SUCCESS, "demo-tc-2", 142L, now.minus(24, ChronoUnit.MINUTES));
            helper.createToolCall(orgId, sup.getId(), "IT_OPERATIONS_AGENT", "it-operations-mcp", "request_laptop_allocation",
                    "{\"employeeId\":\"" + emp106.getId() + "\",\"hardware\":\"MacBook Pro 14\"}", "{\"ticketStatus\":\"OPEN\"}",
                    ToolCallStatus.SUCCESS, "demo-tc-3", 195L, now.minus(24, ChronoUnit.MINUTES));

            AgentExecution off = new AgentExecution();
            off.setOrganizationId(orgId);
            off.setInitiatedByUserId(hrAdmin.getId());
            off.setAgentName("OFFBOARDING_AGENT");
            off.setOriginalRequest("[DEMO] Coordinate exit clearances and request account deactivation approval for Meera Iyer (EMP-107)");
            off.setExecutionPlanJson("{\"steps\":[\"Verify clearances\",\"Queue account deactivation approval gate\"]}");
            off.setCurrentStep("Awaiting human approval for account deactivation");
            off.setStatus(AgentExecutionStatus.AWAITING_APPROVAL);
            off.setSummary("[DEMO] Manager handover and ThinkPad return verified. SSO & email deactivation held pending HR Admin sign-off.");
            off.setStartedAt(now.minus(10, ChronoUnit.MINUTES));
            off = agentExecutionRepository.save(off);

            helper.createToolCall(orgId, off.getId(), "OFFBOARDING_AGENT", "hr-database-mcp", "get_offboarding_status",
                    "{\"employeeId\":\"" + emp107.getId() + "\"}", "{\"status\":\"IT_CLEARANCE_PENDING\",\"assetReturned\":true}",
                    ToolCallStatus.SUCCESS, "demo-tc-4", 104L, now.minus(10, ChronoUnit.MINUTES));
            helper.createToolCall(orgId, off.getId(), "IT_OPERATIONS_AGENT", "it-operations-mcp", "request_account_deactivation",
                    "{\"employeeId\":\"" + emp107.getId() + "\"}", "{\"blocked\":\"Requires APPROVED OFFBOARDING_ACCOUNT_DEACTIVATION\"}",
                    ToolCallStatus.BLOCKED_BY_APPROVAL, "demo-tc-5", 64L, now.minus(9, ChronoUnit.MINUTES));

            AgentExecution comm = new AgentExecution();
            comm.setOrganizationId(orgId);
            comm.setInitiatedByUserId(hrAdmin.getId());
            comm.setAgentName("COMMUNICATION_AGENT");
            comm.setOriginalRequest("[DEMO] Send document verification reminder to Kavya Menon (EMP-108)");
            comm.setExecutionPlanJson("{\"steps\":[\"Check pending documents\",\"Dispatch reminder email\"]}");
            comm.setCurrentStep("Reminder delivered");
            comm.setStatus(AgentExecutionStatus.COMPLETED);
            comm.setSummary("[DEMO] Sent Government ID upload reminder to kavya.menon@acme-demo.peoplepilot.ai.");
            comm.setStartedAt(now.minus(42, ChronoUnit.MINUTES));
            comm.setCompletedAt(now.minus(41, ChronoUnit.MINUTES));
            comm = agentExecutionRepository.save(comm);

            helper.createToolCall(orgId, comm.getId(), "COMMUNICATION_AGENT", "email-mcp", "send_reminder",
                    "{\"recipient\":\"kavya.menon@acme-demo.peoplepilot.ai\"}", "{\"deliveryStatus\":\"SENT\"}",
                    ToolCallStatus.SUCCESS, "demo-tc-7", 132L, now.minus(41, ChronoUnit.MINUTES));
        }

        if (chatSessionRepository.findByOrganizationIdAndUserIdOrderByLastMessageAtDesc(orgId, hrAdmin.getId()).isEmpty()) {
            ChatSession s1 = new ChatSession();
            s1.setOrganizationId(orgId);
            s1.setUserId(hrAdmin.getId());
            s1.setTitle("[DEMO] Onboarding & Exit Clearance Summary");
            s1.setLastMessageAt(Instant.now().minus(10, ChronoUnit.MINUTES));
            s1 = chatSessionRepository.save(s1);

            UUID refExec = agentExecutionRepository.findByOrganizationIdOrderByStartedAtDesc(orgId).stream()
                    .findFirst().map(AgentExecution::getId).orElse(null);

            ChatMessage u = new ChatMessage();
            u.setOrganizationId(orgId);
            u.setSessionId(s1.getId());
            u.setSenderRole("USER");
            u.setContent("Summarize ongoing onboarding and pending approvals.");
            chatMessageRepository.save(u);

            ChatMessage a = new ChatMessage();
            a.setOrganizationId(orgId);
            a.setSessionId(s1.getId());
            a.setSenderRole("ASSISTANT");
            a.setContent("[DEMO] Active onboarding covers Siddharth Joshi (EMP-106), Kavya Menon (EMP-108), Ishita Chatterjee (EMP-113), Tanvi Kulkarni (EMP-114), and Aditya Nair (EMP-115). Approvals queue has offboarding clearance requests awaiting review.");
            a.setExecutionId(refExec);
            chatMessageRepository.save(a);
        }
    }

    private void savePdfDoc(UUID orgId, Employee emp, DocumentType type, String fileName, DocumentStatus status, UUID reviewedBy, String notes) {
        byte[] pdfBytes = ("%PDF-1.4\n% [DEMO] PeoplePilot AI document: " + fileName + "\n%%EOF\n").getBytes(StandardCharsets.US_ASCII);
        DocumentStorageProvider.StoredDocument stored = storageProvider.storeBytes(
                orgId.toString(), emp.getId().toString(), fileName, "application/pdf", pdfBytes);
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

    private void seedDemoIntegrations(Organization org) {
        Map<String, IntegrationConfig> existing = new HashMap<>();
        for (IntegrationConfig cfg : integrationRepository.findByOrganizationIdOrderByProviderTypeAsc(org.getId())) {
            existing.put(cfg.getProviderType(), cfg);
        }
        saveIntegrationIfMissing(existing, org, "EMAIL", "Demo Email Adapter (SMTP / SendGrid)",
                "{\"demo\":true,\"apiKey\":\"demo_sg_****_masked\",\"from\":\"noreply@acme-demo.peoplepilot.ai\"}");
        saveIntegrationIfMissing(existing, org, "CALENDAR", "Demo Calendar Adapter (Google Calendar)",
                "{\"demo\":true,\"oauthClient\":\"demo_gcal_****_masked\",\"calendar\":\"primary\"}");
        saveIntegrationIfMissing(existing, org, "STORAGE", "Demo Local Storage (MinIO S3)",
                "{\"demo\":true,\"accessKey\":\"demo_s3_****_masked\",\"bucket\":\"peoplepilot-demo\"}");
        saveIntegrationIfMissing(existing, org, "IT_TICKETING", "Demo IT Ticketing (Internal / Jira)",
                "{\"demo\":true,\"apiToken\":\"demo_jira_****_masked\",\"projectKey\":\"ITOPS\"}");
    }

    private void saveIntegrationIfMissing(
            Map<String, IntegrationConfig> existing,
            Organization org,
            String providerType,
            String providerName,
            String maskedConfigJson
    ) {
        IntegrationConfig cfg = existing.getOrDefault(providerType, new IntegrationConfig());
        cfg.setOrganizationId(org.getId());
        cfg.setProviderType(providerType);
        cfg.setProviderName(providerName);
        cfg.setMode("MOCK_DEMO");
        cfg.setConfigEncryptedJson(maskedConfigJson);
        cfg.setEnabled(true);
        integrationRepository.save(cfg);
    }

    private void seedDemoKnowledge(Organization org) {
        List<HrKnowledgeDocument> existing = knowledgeRepository.findByOrganizationIdAndApprovedTrueOrderByTitleAscChunkIndexAsc(org.getId());
        Set<String> existingSources = new HashSet<>();
        for (HrKnowledgeDocument d : existing) {
            if (d.getSourceFile() != null) {
                existingSources.add(d.getSourceFile());
            }
        }
        saveKnowledgeIfMissing(existingSources, org, "[DEMO] Annual & Sick Leave Policy", "LEAVE_POLICY", "demo-leave-policy.md",
                "Full-time employees receive 20 days of paid annual leave and 10 days of sick leave per calendar year. Parental leave provides 16 weeks of paid leave for primary caregivers.");
        saveKnowledgeIfMissing(existingSources, org, "[DEMO] Onboarding & Document Policy", "ONBOARDING_POLICY", "demo-onboarding-policy.md",
                "New hires must upload a Government ID, Tax Form, and signed Offer Letter before Day 1. IT provisions laptops and corporate email 24 hours prior to the joining date.");
        saveKnowledgeIfMissing(existingSources, org, "[DEMO] IT Asset Allocation & Return Policy", "IT_ASSET_POLICY", "demo-it-asset-policy.md",
                "All full-time engineers receive a company MacBook Pro and YubiKey 5C prior to joining. Upon offboarding, laptops and badges must be returned before final clearance sign-off.");
        saveKnowledgeIfMissing(existingSources, org, "[DEMO] Exit Clearance & Offboarding Policy", "EXIT_POLICY", "demo-exit-clearance-policy.md",
                "Offboarding requires sequential Manager handover, Asset return, IT access revocation (gated by explicit HR/IT human approval), and final HR exit interview completion.");
    }

    private void saveKnowledgeIfMissing(Set<String> existingSources, Organization org, String title, String category, String sourceFile, String content) {
        if (existingSources.contains(sourceFile)) {
            return;
        }
        HrKnowledgeDocument doc = new HrKnowledgeDocument();
        doc.setOrganizationId(org.getId());
        doc.setTitle(title);
        doc.setCategory(category);
        doc.setSourceFile(sourceFile);
        doc.setContentChunk(content);
        doc.setChunkIndex(0);
        doc.setApproved(true);
        knowledgeRepository.save(doc);
    }

    private User findOrCreateUser(Organization org, String email, String fullName, String passwordHash, RoleName roleName) {
        return userRepository.findByEmailAndOrgSlug(email, org.getSlug())
                .orElseGet(() -> {
                    Role role = roleRepository.findByName(roleName)
                            .orElseThrow(() -> new IllegalStateException("Missing seeded role " + roleName));
                    User user = new User();
                    user.setOrganization(org);
                    user.setEmail(email);
                    user.setFullName(fullName);
                    user.setPasswordHash(passwordHash);
                    user.setStatus("ACTIVE");
                    user.setLastLoginAt(Instant.now().minus(1, ChronoUnit.HOURS));
                    user.setRoles(new HashSet<>(Set.of(role)));
                    return userRepository.save(user);
                });
    }

    private Department findOrCreateDept(Organization org, String name, String code, String desc, User head) {
        return departmentRepository.findByOrganizationIdOrderByNameAsc(org.getId()).stream()
                .filter(d -> code.equalsIgnoreCase(d.getCode()))
                .findFirst()
                .orElseGet(() -> {
                    Department d = new Department();
                    d.setOrganization(org);
                    d.setName(name);
                    d.setCode(code);
                    d.setDescription(desc);
                    d.setHeadUser(head);
                    return departmentRepository.save(d);
                });
    }

    private Employee findOrCreateEmployee(
            Organization org,
            User linkedUser,
            String code,
            String name,
            String email,
            Department dept,
            String designation,
            Employee manager,
            LocalDate joiningDate,
            EmploymentType type,
            String location,
            EmployeeLifecycleStatus status
    ) {
        return employeeRepository.findByOrganizationIdAndEmployeeCodeIgnoreCase(org.getId(), code)
                .map(existing -> {
                    if (linkedUser != null && existing.getUser() == null) {
                        existing.setUser(linkedUser);
                        return employeeRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    Employee e = new Employee();
                    e.setOrganization(org);
                    e.setUser(linkedUser);
                    e.setEmployeeCode(code);
                    e.setFullName(name);
                    e.setEmail(email);
                    e.setDepartment(dept);
                    e.setDesignation(designation);
                    e.setReportingManager(manager);
                    e.setJoiningDate(joiningDate);
                    e.setEmploymentType(type);
                    e.setLocation(location);
                    e.setLifecycleStatus(status);
                    return employeeRepository.save(e);
                });
    }
}
