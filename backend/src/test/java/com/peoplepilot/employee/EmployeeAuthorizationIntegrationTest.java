package com.peoplepilot.employee;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.auth.JwtService;
import com.peoplepilot.department.dto.CreateDepartmentRequest;
import com.peoplepilot.employee.dto.CreateEmployeeRequest;
import com.peoplepilot.employee.dto.UpdateEmployeeRequest;
import com.peoplepilot.user.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmployeeAuthorizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Test
    void enforcesRbacTenantIsolationFieldRedactionAndOptimisticLocking() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        Organization alpha = createOrg("Alpha " + suffix, "alpha-" + suffix);
        Organization beta = createOrg("Beta " + suffix, "beta-" + suffix);

        User alphaHr = createUser(alpha, "hr-" + suffix + "@alpha.io", "Alpha HR", RoleName.HR_ADMIN);
        User alphaIt = createUser(alpha, "it-" + suffix + "@alpha.io", "Alpha IT", RoleName.IT_ADMIN);
        User alphaMgrUser = createUser(alpha, "mgr-" + suffix + "@alpha.io", "Alpha Mgr", RoleName.MANAGER);
        User alphaEmpUser = createUser(alpha, "emp-" + suffix + "@alpha.io", "Alpha Emp", RoleName.EMPLOYEE);
        User betaHr = createUser(beta, "hr-" + suffix + "@beta.io", "Beta HR", RoleName.HR_ADMIN);

        Employee alphaMgrEmployee = createEmployeeEntity(alpha, alphaMgrUser, "EMP-MGR-" + suffix,
                "Alpha Manager", "mgr-emp-" + suffix + "@alpha.io", "+91-8888888888", null);

        String alphaHrToken = jwtService.generateAccessToken(new CustomUserDetails(alphaHr));
        String alphaItToken = jwtService.generateAccessToken(new CustomUserDetails(alphaIt));
        String alphaMgrToken = jwtService.generateAccessToken(new CustomUserDetails(alphaMgrUser));
        String alphaEmpToken = jwtService.generateAccessToken(new CustomUserDetails(alphaEmpUser));
        String betaHrToken = jwtService.generateAccessToken(new CustomUserDetails(betaHr));

        // Swagger/OpenAPI is gated off in test profile
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());

        // HR_ADMIN creates a department
        MvcResult deptRes = mockMvc.perform(post("/api/departments")
                        .header("Authorization", "Bearer " + alphaHrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateDepartmentRequest("Engineering", "ENG", "Core Eng", null))))
                .andExpect(status().isCreated())
                .andReturn();
        UUID deptId = UUID.fromString(objectMapper.readTree(deptRes.getResponse().getContentAsString()).at("/data/id").asText());

        // EMPLOYEE role cannot create employees or view dashboard summary
        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + alphaEmpToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateEmployeeRequest(
                                "EMP-900", "Unauthorized Hire", "unauth@alpha.io", null, deptId,
                                "Engineer", null, LocalDate.now().plusDays(7), EmploymentType.FULL_TIME, "Remote"
                        ))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + alphaEmpToken))
                .andExpect(status().isForbidden());

        // HR_ADMIN creates two employees: one reporting to Alpha Mgr, one not
        MvcResult reportRes = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + alphaHrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateEmployeeRequest(
                                "EMP-501", "Rahul Sharma", "rahul-" + suffix + "@alpha.io", "+91-9999999999",
                                deptId, "Backend Developer", alphaMgrEmployee.getId(), LocalDate.now().plusDays(10),
                                EmploymentType.FULL_TIME, "Bengaluru"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.lifecycleStatus").value("PRE_ONBOARDING"))
                .andReturn();
        JsonNode reportJson = objectMapper.readTree(reportRes.getResponse().getContentAsString());
        String reportEmployeeId = reportJson.at("/data/id").asText();
        long initialVersion = reportJson.at("/data/version").asLong();

        MvcResult otherRes = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + alphaHrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateEmployeeRequest(
                                "EMP-502", "Other Team Dev", "other-" + suffix + "@alpha.io", "+91-7777777777",
                                deptId, "QA Engineer", null, LocalDate.now().plusDays(12),
                                EmploymentType.FULL_TIME, "Mumbai"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String otherEmployeeId = objectMapper.readTree(otherRes.getResponse().getContentAsString()).at("/data/id").asText();

        // Cross-tenant isolation: Beta HR cannot fetch Alpha's employee
        mockMvc.perform(get("/api/employees/" + reportEmployeeId)
                        .header("Authorization", "Bearer " + betaHrToken))
                .andExpect(status().isNotFound());

        // EMPLOYEE cannot fetch another employee's record
        mockMvc.perform(get("/api/employees/" + reportEmployeeId)
                        .header("Authorization", "Bearer " + alphaEmpToken))
                .andExpect(status().isForbidden());

        // MANAGER sees direct report + self, and is forbidden from viewing non-report
        mockMvc.perform(get("/api/employees/" + reportEmployeeId)
                        .header("Authorization", "Bearer " + alphaMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fullName").value("Rahul Sharma"));

        mockMvc.perform(get("/api/employees/" + otherEmployeeId)
                        .header("Authorization", "Bearer " + alphaMgrToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + alphaMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));

        // MANAGER dashboard summary is scoped to direct reports + self (2 employees, not 3)
        mockMvc.perform(get("/api/dashboard/summary")
                        .header("Authorization", "Bearer " + alphaMgrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalEmployees").value(2));

        // IT_ADMIN sees directory for provisioning but personal phone is redacted
        mockMvc.perform(get("/api/employees/" + reportEmployeeId)
                        .header("Authorization", "Bearer " + alphaItToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("rahul-" + suffix + "@alpha.io"))
                .andExpect(jsonPath("$.data.phone").value(nullValue()));

        // Optimistic locking: valid version succeeds and increments version; stale version fails with 409
        UpdateEmployeeRequest validUpdate = new UpdateEmployeeRequest(
                "Rahul Sharma",
                "rahul-" + suffix + "@alpha.io",
                "+91-9999999999",
                deptId,
                "Senior Backend Developer",
                alphaMgrEmployee.getId(),
                LocalDate.now().plusDays(10),
                EmploymentType.FULL_TIME,
                "Bengaluru",
                EmployeeLifecycleStatus.PRE_ONBOARDING,
                initialVersion
        );
        mockMvc.perform(put("/api/employees/" + reportEmployeeId)
                        .header("Authorization", "Bearer " + alphaHrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validUpdate)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.designation").value("Senior Backend Developer"))
                .andExpect(jsonPath("$.data.version").value(initialVersion + 1));

        // Direct lifecycleStatus jump without APPROVED approval is blocked (403 Forbidden)
        UpdateEmployeeRequest blockedStatusJump = new UpdateEmployeeRequest(
                "Rahul Sharma",
                "rahul-" + suffix + "@alpha.io",
                "+91-9999999999",
                deptId,
                "Senior Backend Developer",
                alphaMgrEmployee.getId(),
                LocalDate.now().plusDays(10),
                EmploymentType.FULL_TIME,
                "Bengaluru",
                EmployeeLifecycleStatus.EXITED,
                initialVersion + 1
        );
        mockMvc.perform(put("/api/employees/" + reportEmployeeId)
                        .header("Authorization", "Bearer " + alphaHrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blockedStatusJump)))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/employees/" + reportEmployeeId)
                        .header("Authorization", "Bearer " + alphaHrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validUpdate)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONCURRENT_MODIFICATION"));
    }

    private Organization createOrg(String name, String slug) {
        Organization org = new Organization();
        org.setName(name);
        org.setSlug(slug);
        org.setActive(true);
        return organizationRepository.save(org);
    }

    private User createUser(Organization org, String email, String fullName, RoleName roleName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User u = new User();
        u.setOrganization(org);
        u.setEmail(email);
        u.setFullName(fullName);
        u.setPasswordHash(passwordEncoder.encode("SecretPass123!"));
        u.setStatus("ACTIVE");
        u.setRoles(Set.of(role));
        return userRepository.save(u);
    }

    private Employee createEmployeeEntity(
            Organization org,
            User user,
            String code,
            String name,
            String email,
            String phone,
            Employee manager
    ) {
        Employee e = new Employee();
        e.setOrganization(org);
        e.setUser(user);
        e.setEmployeeCode(code);
        e.setFullName(name);
        e.setEmail(email);
        e.setPhone(phone);
        e.setDesignation("Manager");
        e.setReportingManager(manager);
        e.setJoiningDate(LocalDate.now().minusYears(1));
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setLifecycleStatus(EmployeeLifecycleStatus.ACTIVE);
        return employeeRepository.save(e);
    }
}
