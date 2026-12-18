package com.peoplepilot.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.peoplepilot.approvals.dto.ApprovalDecisionRequest;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.auth.JwtService;
import com.peoplepilot.employee.*;
import com.peoplepilot.integrations.IntegrationController.UpdateIntegrationRequest;
import com.peoplepilot.offboarding.OffboardingStatus;
import com.peoplepilot.offboarding.dto.CreateOffboardingRequest;
import com.peoplepilot.offboarding.dto.OffboardingTransitionRequest;
import com.peoplepilot.user.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase6AnalyticsAndScenariosTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @Test
    void coversDashboardAnalyticsIntegrationsRbacUnsupportedFileAndRejectedApproval() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6);
        Organization org = createOrg("Phase6 " + s, "phase6-" + s);

        User superAdmin = createUser(org, "sa-" + s + "@p6.io", "Super", RoleName.SUPER_ADMIN);
        User hrAdmin = createUser(org, "hr-" + s + "@p6.io", "HR", RoleName.HR_ADMIN);
        User empUser = createUser(org, "emp-" + s + "@p6.io", "Emp", RoleName.EMPLOYEE);
        Employee emp = createEmp(org, empUser, "EMP-P6", "Dev Six", "dev6-" + s + "@p6.io");

        String saToken = jwtService.generateAccessToken(new CustomUserDetails(superAdmin));
        String hrToken = jwtService.generateAccessToken(new CustomUserDetails(hrAdmin));
        String empToken = jwtService.generateAccessToken(new CustomUserDetails(empUser));

        // Analytics endpoints enforce RBAC (EMPLOYEE -> 403, HR_ADMIN -> 200)
        mockMvc.perform(get("/api/dashboard/onboarding").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/dashboard/onboarding").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/dashboard/offboarding").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/dashboard/agent-activity").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.agents.length()").value(7));

        // Integrations RBAC: EMPLOYEE 403, HR_ADMIN cannot PUT (403), SUPER_ADMIN can PUT (200)
        mockMvc.perform(get("/api/integrations").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/integrations/EMAIL")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateIntegrationRequest("SMTP", "MOCK_DEMO", false))))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/integrations/EMAIL")
                        .header("Authorization", "Bearer " + saToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UpdateIntegrationRequest("Demo Email", "MOCK_DEMO", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.providerType").value("EMAIL"));
        mockMvc.perform(get("/api/integrations").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        // Critical Scenario 3: Unsupported/invalid document file type rejected cleanly (400)
        MockMultipartFile exeFile = new MockMultipartFile(
                "file", "malware.exe", "application/octet-stream", "MZ".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/documents/upload")
                        .file(exeFile)
                        .param("employeeId", emp.getId().toString())
                        .param("documentType", "GOVERNMENT_ID")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_FILE_TYPE"));

        // Critical Scenario 7: Rejected approval keeps offboarding account deactivation blocked (403)
        MvcResult offRes = mockMvc.perform(post("/api/offboarding")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOffboardingRequest(
                                emp.getId(), "RESIGNATION", "Moving on",
                                LocalDate.now().minusDays(2), LocalDate.now().plusDays(5), null
                        ))))
                .andExpect(status().isCreated()).andReturn();
        String offId = objectMapper.readTree(offRes.getResponse().getContentAsString()).at("/data/id").asText();

        mockMvc.perform(post("/api/offboarding/" + offId + "/start").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk());

        MvcResult pendingRes = mockMvc.perform(get("/api/approvals/pending").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk()).andReturn();
        String deactAppId = null;
        long deactVer = 0;
        for (JsonNode a : objectMapper.readTree(pendingRes.getResponse().getContentAsString()).at("/data")) {
            if ("OFFBOARDING_ACCOUNT_DEACTIVATION".equals(a.get("actionType").asText())) {
                deactAppId = a.get("id").asText();
                deactVer = a.get("version").asLong();
            }
        }

        mockMvc.perform(post("/api/approvals/" + deactAppId + "/reject")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ApprovalDecisionRequest(deactVer, "Hold deactivation"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REJECTED"));

        MvcResult offGet = mockMvc.perform(get("/api/offboarding/" + offId).header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk()).andReturn();
        long offVer = objectMapper.readTree(offGet.getResponse().getContentAsString()).at("/data/version").asLong();

        mockMvc.perform(post("/api/offboarding/" + offId + "/transition")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OffboardingTransitionRequest(
                                OffboardingStatus.ASSET_RETURN_PENDING, offVer, true, null, true, null
                        ))))
                .andExpect(status().isForbidden());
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

    private Employee createEmp(Organization org, User user, String code, String name, String email) {
        Employee e = new Employee();
        e.setOrganization(org);
        e.setUser(user);
        e.setEmployeeCode(code);
        e.setFullName(name);
        e.setEmail(email);
        e.setDesignation("Engineer");
        e.setJoiningDate(LocalDate.now());
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setLifecycleStatus(EmployeeLifecycleStatus.ACTIVE);
        return employeeRepository.save(e);
    }
}
