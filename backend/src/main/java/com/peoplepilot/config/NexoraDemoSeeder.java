package com.peoplepilot.config;

import com.peoplepilot.ai.memory.HrKnowledgeDocument;
import com.peoplepilot.ai.memory.HrKnowledgeDocumentRepository;
import com.peoplepilot.department.Department;
import com.peoplepilot.department.DepartmentRepository;
import com.peoplepilot.employee.Employee;
import com.peoplepilot.employee.EmployeeLifecycleStatus;
import com.peoplepilot.employee.EmployeeRepository;
import com.peoplepilot.employee.EmploymentType;
import com.peoplepilot.integrations.IntegrationConfig;
import com.peoplepilot.integrations.IntegrationConfigRepository;
import com.peoplepilot.user.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Idempotent [DEMO] workspace seeder for Nexora Technologies (`nexora-demo`)
 * and local evaluation enrichment of starter `acme` workspace when nearly empty.
 * Strictly disabled unless `peoplepilot.seed.demo-enabled=true`.
 */
@Component
@Order(20)
@ConditionalOnProperty(name = "peoplepilot.seed.demo-enabled", havingValue = "true")
public class NexoraDemoSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(NexoraDemoSeeder.class);

    private final OrganizationRepository organizationRepository;
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final EmployeeRepository employeeRepository;
    private final HrKnowledgeDocumentRepository knowledgeRepository;
    private final IntegrationConfigRepository integrationRepository;
    private final PasswordEncoder passwordEncoder;
    private final NexoraDemoDatasetHelper helper;

    public NexoraDemoSeeder(
            OrganizationRepository organizationRepository,
            RoleRepository roleRepository,
            UserRepository userRepository,
            DepartmentRepository departmentRepository,
            EmployeeRepository employeeRepository,
            HrKnowledgeDocumentRepository knowledgeRepository,
            IntegrationConfigRepository integrationRepository,
            PasswordEncoder passwordEncoder,
            NexoraDemoDatasetHelper helper
    ) {
        this.organizationRepository = organizationRepository;
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.employeeRepository = employeeRepository;
        this.knowledgeRepository = knowledgeRepository;
        this.integrationRepository = integrationRepository;
        this.passwordEncoder = passwordEncoder;
        this.helper = helper;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Organization nexora = organizationRepository.findBySlug("nexora-demo")
                .orElseGet(this::createOrganization);
        seedFullWorkspace(nexora, "nexora.example", null);

        // If user registered a starter `acme` org on local-dev that only has 0-3 employees and 0 departments
        // (or already received the EMP1024 demo batch), enrich it idempotently while preserving user records (e.g. Rahul).
        organizationRepository.findBySlug("acme").ifPresent(acmeOrg -> {
            UUID orgId = acmeOrg.getId();
            if ((departmentRepository.countByOrganizationId(orgId) == 0 && employeeRepository.countByOrganizationId(orgId) <= 3)
                    || employeeRepository.existsByOrganizationIdAndEmployeeCodeIgnoreCase(orgId, "EMP1024")) {
                User ownerUser = userRepository.findByOrganizationIdOrderByFullNameAsc(orgId)
                        .stream()
                        .min(java.util.Comparator.comparing(User::getCreatedAt))
                        .orElse(null);
                seedFullWorkspace(acmeOrg, "acme.example", ownerUser);
                log.info("[DEMO SEED] Populated existing local-dev `acme` workspace with Nexora-style [DEMO] team & workflows");
            }
        });
    }

    private void seedFullWorkspace(Organization org, String emailDomain, User primaryAdmin) {
        final UUID orgId = org.getId();
        String pass = passwordEncoder.encode("DemoPass123!");

        User superAdmin = primaryAdmin != null
                ? primaryAdmin
                : findOrCreateUser(org, "vikramaditya.rao@" + emailDomain, "Vikramaditya Rao", pass, RoleName.SUPER_ADMIN);
        User hrAdmin = primaryAdmin != null
                ? primaryAdmin
                : findOrCreateUser(org, "priya.mehta@" + emailDomain, "Priya Mehta", pass, RoleName.HR_ADMIN);
        User hrManager = findOrCreateUser(org, "meera.joshi@" + emailDomain, "Meera Joshi", pass, RoleName.HR_MANAGER);
        User itAdmin = findOrCreateUser(org, "kabir.malhotra@" + emailDomain, "Kabir Malhotra", pass, RoleName.IT_ADMIN);
        User prodManager = findOrCreateUser(org, "ananya.gupta@" + emailDomain, "Ananya Gupta", pass, RoleName.MANAGER);
        User empUser = findOrCreateUser(org, "rohan.verma@" + emailDomain, "Rohan Verma", pass, RoleName.EMPLOYEE);

        Department eng = findOrCreateDept(org, "Engineering", "ENG", "[DEMO] Core platform and application engineering", superAdmin);
        Department hr = findOrCreateDept(org, "Human Resources", "HR", "[DEMO] People operations, onboarding, and talent acquisition", hrAdmin);
        Department prod = findOrCreateDept(org, "Product Management", "PROD", "[DEMO] Product strategy, roadmap, and design", prodManager);
        Department mkt = findOrCreateDept(org, "Marketing", "MKT", "[DEMO] Brand, growth, and demand generation", hrAdmin);
        Department sales = findOrCreateDept(org, "Sales", "SALES", "[DEMO] Enterprise revenue and partnerships", superAdmin);
        Department fin = findOrCreateDept(org, "Finance", "FIN", "[DEMO] FP&A, payroll compliance, and accounting", hrAdmin);
        Department it = findOrCreateDept(org, "IT Operations", "IT", "[DEMO] Cloud infrastructure, endpoints, and identity", itAdmin);
        Department cs = findOrCreateDept(org, "Customer Success", "CS", "[DEMO] Customer onboarding and enterprise support", hrManager);

        Map<String, Employee> employees = new LinkedHashMap<>();
        Employee e1002 = emp(org, primaryAdmin != null ? null : hrAdmin, "EMP1002", "Priya Mehta", "priya.mehta@" + emailDomain, "+91-98110-10002",
                hr, "HR Manager", null, LocalDate.now().minusYears(3), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE);
        Employee e1001 = emp(org, primaryAdmin != null ? null : superAdmin, "EMP1001", "Aarav Sharma", "aarav.sharma@" + emailDomain, "+91-98110-10001",
                eng, "Senior Backend Developer", e1002, LocalDate.now().minusMonths(4), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE);
        Employee e1004 = emp(org, prodManager, "EMP1004", "Ananya Gupta", "ananya.gupta@" + emailDomain, "+91-98110-10004",
                prod, "Product Manager", e1002, LocalDate.now().minusYears(2), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE);
        Employee e1005 = emp(org, itAdmin, "EMP1005", "Kabir Malhotra", "kabir.malhotra@" + emailDomain, "+91-98110-10005",
                it, "DevOps Engineer", e1001, LocalDate.now().minusMonths(18), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE);

        employees.put("EMP1001", e1001);
        employees.put("EMP1002", e1002);
        employees.put("EMP1003", emp(org, empUser, "EMP1003", "Rohan Verma", "rohan.verma@" + emailDomain, "+91-98110-10003",
                eng, "Frontend Developer", e1001, LocalDate.now().minusMonths(5), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1004", e1004);
        employees.put("EMP1005", e1005);
        employees.put("EMP1006", emp(org, null, "EMP1006", "Ishita Kapoor", "ishita.kapoor@" + emailDomain, "+91-98110-10006",
                prod, "UI/UX Designer", e1004, LocalDate.now().minusMonths(3), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1007", emp(org, null, "EMP1007", "Arjun Singh", "arjun.singh@" + emailDomain, "+91-98110-10007",
                eng, "Software Engineer", e1001, LocalDate.now().minusMonths(4), EmploymentType.FULL_TIME, "Bengaluru, Karnataka", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1008", emp(org, hrManager, "EMP1008", "Meera Joshi", "meera.joshi@" + emailDomain, "+91-98110-10008",
                hr, "Talent Acquisition Specialist", e1002, LocalDate.now().minusMonths(10), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1009", emp(org, null, "EMP1009", "Aditya Khanna", "aditya.khanna@" + emailDomain, "+91-98110-10009",
                fin, "Data Analyst", e1002, LocalDate.now().minusMonths(2), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1010", emp(org, null, "EMP1010", "Sneha Agarwal", "sneha.agarwal@" + emailDomain, "+91-98110-10010",
                mkt, "Marketing Executive", e1004, LocalDate.now().minusMonths(3), EmploymentType.FULL_TIME, "Mumbai, Maharashtra", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1011", emp(org, null, "EMP1011", "Siddharth Menon", "siddharth.menon@" + emailDomain, "+91-98110-10011",
                sales, "Enterprise Sales Lead", e1002, LocalDate.now().minusMonths(14), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1012", emp(org, null, "EMP1012", "Divya Iyer", "divya.iyer@" + emailDomain, "+91-98110-10012",
                cs, "Customer Success Manager", e1004, LocalDate.now().minusMonths(1), EmploymentType.FULL_TIME, "Bengaluru, Karnataka", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1013", emp(org, null, "EMP1013", "Vivek Kulkarni", "vivek.kulkarni@" + emailDomain, "+91-98110-10013",
                eng, "Staff QA Engineer", e1001, LocalDate.now().minusMonths(11), EmploymentType.FULL_TIME, "Pune, Maharashtra", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1014", emp(org, null, "EMP1014", "Neha Nair", "neha.nair@" + emailDomain, "+91-98110-10014",
                fin, "Financial Controller", e1002, LocalDate.now().minusYears(2), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1015", emp(org, null, "EMP1015", "Vikram Sethi", "vikram.sethi@" + emailDomain, "+91-98110-10015",
                sales, "Senior Solutions Architect", e1002, LocalDate.now().minusYears(1), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP1016", emp(org, null, "EMP1016", "Tanvi Deshmukh", "tanvi.deshmukh@" + emailDomain, "+91-98110-10016",
                mkt, "Growth Marketing Manager", e1004, LocalDate.now().minusMonths(2), EmploymentType.FULL_TIME, "Remote - India", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1017", emp(org, null, "EMP1017", "Harshvardhan Patel", "harshvardhan.patel@" + emailDomain, "+91-98110-10017",
                it, "Cloud Security Lead", e1005, LocalDate.now().minusMonths(1), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1018", emp(org, null, "EMP1018", "Pooja Nair", "pooja.nair@" + emailDomain, "+91-98110-10018",
                cs, "Technical Support Lead", e1004, LocalDate.now().minusMonths(16), EmploymentType.FULL_TIME, "Bengaluru, Karnataka", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP1019", emp(org, null, "EMP1019", "Simran Kaur", "simran.kaur@" + emailDomain, "+91-98110-10019",
                prod, "Product Designer", e1004, LocalDate.now().minusDays(18), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1020", emp(org, null, "EMP1020", "Dev Malhotra", "dev.malhotra@" + emailDomain, "+91-98110-10020",
                eng, "Software Engineer", e1001, LocalDate.now().plusDays(6), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP1021", emp(org, null, "EMP1021", "Karan Mehta", "karan.mehta@" + emailDomain, "+91-98110-10021",
                it, "DevOps Engineer", e1005, LocalDate.now().plusDays(3), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP1022", emp(org, null, "EMP1022", "Rahul Bansal", "rahul.bansal@" + emailDomain, "+91-98110-10022",
                sales, "Account Executive", e1002, LocalDate.now().minusMonths(19), EmploymentType.FULL_TIME, "Mumbai, Maharashtra", EmployeeLifecycleStatus.OFFBOARDING));
        employees.put("EMP1023", emp(org, null, "EMP1023", "Nisha Verma", "nisha.verma@" + emailDomain, "+91-98110-10023",
                fin, "Data Analyst", e1002, LocalDate.now().plusDays(8), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP1024", emp(org, null, "EMP1024", "Rahul Sharma", "rahul.sharma@" + emailDomain, "+91-98110-10024",
                eng, "Backend Developer", e1001, LocalDate.now().plusDays(2), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP1025", emp(org, null, "EMP1025", "Tanya Gupta", "tanya.gupta@" + emailDomain, "+91-98110-10025",
                hr, "HR Associate", e1002, LocalDate.now().plusDays(5), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP1026", emp(org, null, "EMP1026", "Yash Arora", "yash.arora@" + emailDomain, "+91-98110-10026",
                eng, "QA Engineer", e1001, LocalDate.now().plusDays(4), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ONBOARDING));
        employees.put("EMP1027", emp(org, null, "EMP1027", "Ananya Kapoor", "ananya.kapoor@" + emailDomain, "+91-98110-10027",
                mkt, "Marketing Executive", e1004, LocalDate.now().minusDays(10), EmploymentType.FULL_TIME, "Gurugram, Haryana", EmployeeLifecycleStatus.ACTIVE));
        employees.put("EMP1028", emp(org, null, "EMP1028", "Reyansh Saxena", "reyansh.saxena@" + emailDomain, "+91-98110-10028",
                cs, "Customer Onboarding Specialist", e1004, LocalDate.now().plusDays(11), EmploymentType.CONTRACT, "Remote - India", EmployeeLifecycleStatus.PRE_ONBOARDING));
        employees.put("EMP1029", emp(org, null, "EMP1029", "Ira Sen", "ira.sen@" + emailDomain, "+91-98110-10029",
                eng, "Platform Intern", e1001, LocalDate.now().plusDays(15), EmploymentType.INTERN, "Gurugram, Haryana", EmployeeLifecycleStatus.PRE_ONBOARDING));

        seedKnowledge(org);
        seedIntegrations(org, emailDomain);
        helper.seedNexoraWorkflowsAndData(orgId, superAdmin, hrAdmin, hrManager, itAdmin, prodManager, empUser, employees);

        log.info("[DEMO SEED] Workspace `{}` ready with {} employees across 8 departments", org.getSlug(), employees.size());
    }

    private Organization createOrganization() {
        Organization org = new Organization();
        org.setName("Nexora Technologies [DEMO]");
        org.setSlug("nexora-demo");
        org.setActive(true);
        return organizationRepository.save(org);
    }

    private void seedKnowledge(Organization org) {
        List<HrKnowledgeDocument> existing = knowledgeRepository.findByOrganizationIdAndApprovedTrueOrderByTitleAscChunkIndexAsc(org.getId());
        Set<String> sources = new HashSet<>();
        for (HrKnowledgeDocument d : existing) {
            if (d.getSourceFile() != null) sources.add(d.getSourceFile());
        }
        saveKnowledgeIfMissing(sources, org, "[DEMO] Annual & Sick Leave Policy", "LEAVE_POLICY", "nexora-leave-policy.md",
                "Full-time employees receive 22 days of paid annual leave and 12 days of sick leave per calendar year, plus 26 weeks of maternity leave.");
        saveKnowledgeIfMissing(sources, org, "[DEMO] Onboarding & KYC Document Policy", "ONBOARDING_POLICY", "nexora-onboarding-policy.md",
                "New hires at Gurugram HQ or remote India must upload Aadhaar, PAN, signed Offer Letter, Employment Agreement, and Bank Details before joining.");
        saveKnowledgeIfMissing(sources, org, "[DEMO] IT Asset Allocation & Return Policy", "IT_ASSET_POLICY", "nexora-it-asset-policy.md",
                "IT Operations allocates corporate laptops and corporate accounts 48 hours before joining. Hardware returns are verified prior to final exit clearance.");
        saveKnowledgeIfMissing(sources, org, "[DEMO] Exit Clearance & Offboarding Policy", "EXIT_POLICY", "nexora-exit-policy.md",
                "Exiting employees complete manager handover, laptop/badge return, HR exit interview, and approval-gated SSO/email deactivation before relieving letters are released.");
    }

    private void saveKnowledgeIfMissing(Set<String> sources, Organization org, String title, String category, String file, String content) {
        if (sources.contains(file)) return;
        HrKnowledgeDocument doc = new HrKnowledgeDocument();
        doc.setOrganizationId(org.getId());
        doc.setTitle(title);
        doc.setCategory(category);
        doc.setSourceFile(file);
        doc.setContentChunk(content);
        doc.setChunkIndex(0);
        doc.setApproved(true);
        knowledgeRepository.save(doc);
    }

    private void seedIntegrations(Organization org, String domain) {
        Map<String, IntegrationConfig> existing = new HashMap<>();
        for (IntegrationConfig cfg : integrationRepository.findByOrganizationIdOrderByProviderTypeAsc(org.getId())) {
            existing.put(cfg.getProviderType(), cfg);
        }
        upsertIntegration(existing, org, "CLAUDE_AI", "Claude AI Orchestrator", "MOCK_DEMO", true, "{\"demo\":true,\"apiKey\":\"demo_claude_****_masked\"}");
        upsertIntegration(existing, org, "EMAIL", "Email Adapter (SMTP / SendGrid)", "MOCK_DEMO", true, "{\"demo\":true,\"from\":\"hr@" + domain + "\"}");
        upsertIntegration(existing, org, "GOOGLE_CALENDAR", "Google Calendar", "NOT_CONNECTED", false, null);
        upsertIntegration(existing, org, "HR_DATABASE_MCP", "HR Database MCP Server", "MOCK_DEMO", true, "{\"demo\":true,\"transport\":\"stdio/http\"}");
        upsertIntegration(existing, org, "IT_OPERATIONS_MCP", "IT Operations MCP Server", "MOCK_DEMO", true, "{\"demo\":true,\"transport\":\"stdio/http\"}");
        upsertIntegration(existing, org, "DOCUMENT_MCP", "Document MCP Server", "MOCK_DEMO", true, "{\"demo\":true,\"storage\":\"local-demo\"}");
    }

    private void upsertIntegration(Map<String, IntegrationConfig> existing, Organization org, String type, String name, String mode, boolean enabled, String cfgJson) {
        IntegrationConfig cfg = existing.getOrDefault(type, new IntegrationConfig());
        cfg.setOrganizationId(org.getId());
        cfg.setProviderType(type);
        cfg.setProviderName(name);
        cfg.setMode(mode);
        cfg.setEnabled(enabled);
        cfg.setConfigEncryptedJson(cfgJson);
        integrationRepository.save(cfg);
    }

    private User findOrCreateUser(Organization org, String email, String fullName, String passHash, RoleName roleName) {
        return userRepository.findByEmailAndOrgSlug(email, org.getSlug())
                .orElseGet(() -> {
                    Role role = roleRepository.findByName(roleName)
                            .orElseThrow(() -> new IllegalStateException("Missing seeded role " + roleName));
                    User user = new User();
                    user.setOrganization(org);
                    user.setEmail(email);
                    user.setFullName(fullName);
                    user.setPasswordHash(passHash);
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

    private Employee emp(
            Organization org,
            User user,
            String code,
            String name,
            String email,
            String phone,
            Department dept,
            String designation,
            Employee manager,
            LocalDate joiningDate,
            EmploymentType type,
            String location,
            EmployeeLifecycleStatus status
    ) {
        Optional<Employee> existingByCode = employeeRepository.findByOrganizationIdAndEmployeeCodeIgnoreCase(org.getId(), code);
        if (existingByCode.isPresent()) {
            Employee existing = existingByCode.get();
            if (user != null && existing.getUser() == null) {
                existing.setUser(user);
                return employeeRepository.save(existing);
            }
            return existing;
        }
        if (employeeRepository.existsByOrganizationIdAndEmailIgnoreCase(org.getId(), email)) {
            return null;
        }
        Employee e = new Employee();
        e.setOrganization(org);
        e.setUser(user);
        e.setEmployeeCode(code);
        e.setFullName(name);
        e.setEmail(email);
        e.setPhone(phone);
        e.setDepartment(dept);
        e.setDesignation(designation);
        e.setReportingManager(manager);
        e.setJoiningDate(joiningDate);
        e.setEmploymentType(type);
        e.setLocation(location);
        e.setLifecycleStatus(status);
        return employeeRepository.save(e);
    }
}
