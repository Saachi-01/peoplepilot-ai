package com.peoplepilot.workflows;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.peoplepilot.approvals.ApprovalActionType;
import com.peoplepilot.approvals.dto.ApprovalDecisionRequest;
import com.peoplepilot.approvals.dto.CreateApprovalRequest;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.auth.JwtService;
import com.peoplepilot.documents.DocumentStatus;
import com.peoplepilot.documents.dto.DocumentOverrideRequest;
import com.peoplepilot.employee.*;
import com.peoplepilot.offboarding.OffboardingStatus;
import com.peoplepilot.offboarding.dto.CreateOffboardingRequest;
import com.peoplepilot.offboarding.dto.OffboardingTransitionRequest;
import com.peoplepilot.onboarding.OnboardingStatus;
import com.peoplepilot.onboarding.dto.CreateOnboardingRequest;
import com.peoplepilot.onboarding.dto.OnboardingTransitionRequest;
import com.peoplepilot.tasks.dto.CompleteTaskRequest;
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
class WorkflowsAndApprovalsIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @Test
    void onboardingStateMachineAndTaskEnforcement() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6);
        Organization orgA = createOrg("OrgA " + s, "orga-" + s);
        Organization orgB = createOrg("OrgB " + s, "orgb-" + s);

        User hrA = createUser(orgA, "hr-" + s + "@a.io", "HR A", RoleName.HR_ADMIN);
        User empUserA = createUser(orgA, "emp-" + s + "@a.io", "Emp A", RoleName.EMPLOYEE);
        User otherEmpUserA = createUser(orgA, "other-" + s + "@a.io", "Other A", RoleName.EMPLOYEE);
        User hrB = createUser(orgB, "hr-" + s + "@b.io", "HR B", RoleName.HR_ADMIN);

        Employee empA = createEmp(orgA, empUserA, "EMP-1", "Rahul Sharma", "rahul-" + s + "@a.io", null);
        createEmp(orgA, otherEmpUserA, "EMP-2", "Other User", "other-" + s + "@a.io", null);

        String hrToken = jwtService.generateAccessToken(new CustomUserDetails(hrA));
        String empToken = jwtService.generateAccessToken(new CustomUserDetails(empUserA));
        String otherEmpToken = jwtService.generateAccessToken(new CustomUserDetails(otherEmpUserA));
        String hrBToken = jwtService.generateAccessToken(new CustomUserDetails(hrB));

        // Create onboarding
        MvcResult createRes = mockMvc.perform(post("/api/onboarding")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOnboardingRequest(empA.getId(), LocalDate.now().plusDays(7), null))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andReturn();
        String wfId = objectMapper.readTree(createRes.getResponse().getContentAsString()).at("/data/id").asText();

        // Duplicate active onboarding rejected (409)
        mockMvc.perform(post("/api/onboarding")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOnboardingRequest(empA.getId(), null, null))))
                .andExpect(status().isConflict());

        // Start onboarding
        MvcResult startRes = mockMvc.perform(post("/api/onboarding/" + wfId + "/start")
                        .header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andReturn();
        long wfVersion = objectMapper.readTree(startRes.getResponse().getContentAsString()).at("/data/version").asLong();

        // Other employee cannot view empA's onboarding (403); Org B HR gets 404
        mockMvc.perform(get("/api/onboarding/" + wfId).header("Authorization", "Bearer " + otherEmpToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/onboarding/" + wfId).header("Authorization", "Bearer " + hrBToken))
                .andExpect(status().isNotFound());
        // Own employee CAN view own onboarding
        mockMvc.perform(get("/api/onboarding/" + wfId).header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk());

        // Cannot complete onboarding while mandatory tasks are pending (409)
        mockMvc.perform(post("/api/onboarding/" + wfId + "/transition")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OnboardingTransitionRequest(OnboardingStatus.COMPLETED, wfVersion))))
                .andExpect(status().isConflict());

        // Complete all tasks
        MvcResult tasksRes = mockMvc.perform(get("/api/onboarding/" + wfId + "/tasks")
                        .header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode tasks = objectMapper.readTree(tasksRes.getResponse().getContentAsString()).at("/data");
        for (JsonNode t : tasks) {
            mockMvc.perform(post("/api/tasks/" + t.get("id").asText() + "/complete")
                            .header("Authorization", "Bearer " + hrToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new CompleteTaskRequest(t.get("version").asLong()))))
                    .andExpect(status().isOk());
        }

        // Refresh workflow version (incremented when tasks updated progress)
        MvcResult wfGet = mockMvc.perform(get("/api/onboarding/" + wfId).header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.progressPercent").value(100))
                .andReturn();
        long latestVersion = objectMapper.readTree(wfGet.getResponse().getContentAsString()).at("/data/version").asLong();

        // Stale version fails with 409
        mockMvc.perform(post("/api/onboarding/" + wfId + "/transition")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OnboardingTransitionRequest(OnboardingStatus.COMPLETED, wfVersion))))
                .andExpect(status().isConflict());

        // Valid version completes onboarding and transitions employee to ACTIVE
        mockMvc.perform(post("/api/onboarding/" + wfId + "/transition")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OnboardingTransitionRequest(OnboardingStatus.COMPLETED, latestVersion))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(get("/api/employees/" + empA.getId()).header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lifecycleStatus").value("ACTIVE"));
    }

    @Test
    void offboardingApprovalGatesAndDocumentSecurity() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6);
        Organization org = createOrg("ExitOrg " + s, "exitorg-" + s);

        User hr = createUser(org, "hr-" + s + "@e.io", "HR Exit", RoleName.HR_ADMIN);
        User it = createUser(org, "it-" + s + "@e.io", "IT Exit", RoleName.IT_ADMIN);
        User mgr = createUser(org, "mgr-" + s + "@e.io", "Mgr Exit", RoleName.MANAGER);
        User empUser = createUser(org, "emp-" + s + "@e.io", "Emp Exit", RoleName.EMPLOYEE);
        User otherEmpUser = createUser(org, "other-" + s + "@e.io", "Other Emp", RoleName.EMPLOYEE);

        Employee mgrEmp = createEmp(org, mgr, "EMP-M1", "Mgr Name", "mgr-e-" + s + "@e.io", null);
        Employee emp = createEmp(org, empUser, "EMP-E1", "Exiting Dev", "dev-e-" + s + "@e.io", mgrEmp);
        Employee otherEmp = createEmp(org, otherEmpUser, "EMP-E2", "Unrelated Dev", "other-e-" + s + "@e.io", null);

        String hrToken = jwtService.generateAccessToken(new CustomUserDetails(hr));
        String itToken = jwtService.generateAccessToken(new CustomUserDetails(it));
        String mgrToken = jwtService.generateAccessToken(new CustomUserDetails(mgr));
        String empToken = jwtService.generateAccessToken(new CustomUserDetails(empUser));

        // Document RBAC & approval-gated override
        MockMultipartFile pdf = new MockMultipartFile("file", "id.pdf", "application/pdf", "%PDF-1.4 sample".getBytes(StandardCharsets.UTF_8));
        MvcResult uploadRes = mockMvc.perform(multipart("/api/documents/upload")
                        .file(pdf)
                        .param("employeeId", emp.getId().toString())
                        .param("documentType", "GOVERNMENT_ID")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("UPLOADED"))
                .andReturn();
        String docId = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).at("/data/id").asText();
        long docVersion = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).at("/data/version").asLong();

        // Employee cannot upload for another employee; IT_ADMIN cannot view/download employee docs
        mockMvc.perform(multipart("/api/documents/upload")
                        .file(pdf)
                        .param("employeeId", otherEmp.getId().toString())
                        .param("documentType", "GOVERNMENT_ID")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/documents/" + docId + "/download").header("Authorization", "Bearer " + itToken))
                .andExpect(status().isForbidden());

        // Document status override blocked without APPROVED approval (403)
        mockMvc.perform(post("/api/documents/" + docId + "/override-status")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DocumentOverrideRequest(DocumentStatus.OVERRIDDEN, docVersion, "Manual override"))))
                .andExpect(status().isForbidden());

        // Request & approve DOCUMENT_STATUS_OVERRIDE -> override succeeds
        MvcResult docAppRes = mockMvc.perform(post("/api/approvals")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateApprovalRequest(
                                ApprovalActionType.DOCUMENT_STATUS_OVERRIDE, "EMPLOYEE_DOCUMENT", UUID.fromString(docId),
                                null, null, "Verified physical copy in person", null
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String docAppId = objectMapper.readTree(docAppRes.getResponse().getContentAsString()).at("/data/id").asText();
        long docAppVer = objectMapper.readTree(docAppRes.getResponse().getContentAsString()).at("/data/version").asLong();

        mockMvc.perform(post("/api/approvals/" + docAppId + "/approve")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ApprovalDecisionRequest(docAppVer, "Approved override"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/documents/" + docId + "/override-status")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new DocumentOverrideRequest(DocumentStatus.OVERRIDDEN, docVersion, "Manual override"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OVERRIDDEN"));

        // Offboarding initiation & approval gate enforcement
        MvcResult offRes = mockMvc.perform(post("/api/offboarding")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateOffboardingRequest(
                                emp.getId(), "RESIGNATION", "Career move",
                                LocalDate.now().minusDays(10), LocalDate.now().plusDays(5), mgrEmp.getId()
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        String offId = objectMapper.readTree(offRes.getResponse().getContentAsString()).at("/data/id").asText();

        // Employee cannot view offboarding or approvals
        mockMvc.perform(get("/api/offboarding/" + offId).header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/approvals/pending").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/offboarding/" + offId + "/start")
                        .header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("MANAGER_CLEARANCE"));

        // Manager clears direct report -> ASSET_RETURN_PENDING
        MvcResult offGet1 = mockMvc.perform(get("/api/offboarding/" + offId).header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isOk()).andReturn();
        long offVer1 = objectMapper.readTree(offGet1.getResponse().getContentAsString()).at("/data/version").asLong();

        MvcResult mgrClearRes = mockMvc.perform(post("/api/offboarding/" + offId + "/transition")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OffboardingTransitionRequest(
                                OffboardingStatus.ASSET_RETURN_PENDING, offVer1, true, null, null, null
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.managerCleared").value(true))
                .andReturn();
        long offVer2 = objectMapper.readTree(mgrClearRes.getResponse().getContentAsString()).at("/data/version").asLong();

        // IT Admin marks asset returned -> IT_CLEARANCE_PENDING
        MvcResult itAssetRes = mockMvc.perform(post("/api/offboarding/" + offId + "/transition")
                        .header("Authorization", "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OffboardingTransitionRequest(
                                OffboardingStatus.IT_CLEARANCE_PENDING, offVer2, null, true, null, null
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        long offVer3 = objectMapper.readTree(itAssetRes.getResponse().getContentAsString()).at("/data/version").asLong();

        // IT clearance / deactivation MUST fail without APPROVED OFFBOARDING_ACCOUNT_DEACTIVATION approval (403)
        mockMvc.perform(post("/api/offboarding/" + offId + "/transition")
                        .header("Authorization", "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OffboardingTransitionRequest(
                                OffboardingStatus.HR_CLEARANCE_PENDING, offVer3, null, null, true, null
                        ))))
                .andExpect(status().isForbidden());

        // IT Admin approves OFFBOARDING_ACCOUNT_DEACTIVATION
        MvcResult pendingRes = mockMvc.perform(get("/api/approvals/pending").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk()).andReturn();
        JsonNode pendingList = objectMapper.readTree(pendingRes.getResponse().getContentAsString()).at("/data");
        String deactAppId = null;
        long deactAppVer = 0;
        String finalAppId = null;
        long finalAppVer = 0;
        for (JsonNode a : pendingList) {
            if ("OFFBOARDING_ACCOUNT_DEACTIVATION".equals(a.get("actionType").asText())) {
                deactAppId = a.get("id").asText();
                deactAppVer = a.get("version").asLong();
            } else if ("OFFBOARDING_FINAL_CLEARANCE".equals(a.get("actionType").asText())) {
                finalAppId = a.get("id").asText();
                finalAppVer = a.get("version").asLong();
            }
        }

        // Stale approval version fails (409)
        mockMvc.perform(post("/api/approvals/" + deactAppId + "/approve")
                        .header("Authorization", "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ApprovalDecisionRequest(deactAppVer + 99, "stale"))))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/approvals/" + deactAppId + "/approve")
                        .header("Authorization", "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ApprovalDecisionRequest(deactAppVer, "IT deactivation approved"))))
                .andExpect(status().isOk());

        // Now IT clearance succeeds
        MvcResult itClearRes = mockMvc.perform(post("/api/offboarding/" + offId + "/transition")
                        .header("Authorization", "Bearer " + itToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OffboardingTransitionRequest(
                                OffboardingStatus.HR_CLEARANCE_PENDING, offVer3, null, null, true, null
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.itCleared").value(true))
                .andReturn();
        long offVer4 = objectMapper.readTree(itClearRes.getResponse().getContentAsString()).at("/data/version").asLong();

        // Complete all offboarding tasks
        MvcResult tasksRes = mockMvc.perform(get("/api/tasks?workflowType=OFFBOARDING&workflowId=" + offId)
                        .header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk()).andReturn();
        for (JsonNode t : objectMapper.readTree(tasksRes.getResponse().getContentAsString()).at("/data")) {
            mockMvc.perform(post("/api/tasks/" + t.get("id").asText() + "/complete")
                            .header("Authorization", "Bearer " + hrToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(new CompleteTaskRequest(t.get("version").asLong()))))
                    .andExpect(status().isOk());
        }

        // Refresh version after task completion
        MvcResult offGet2 = mockMvc.perform(get("/api/offboarding/" + offId).header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk()).andReturn();
        long offVer5 = objectMapper.readTree(offGet2.getResponse().getContentAsString()).at("/data/version").asLong();

        // Final completion blocked until OFFBOARDING_FINAL_CLEARANCE is APPROVED (403)
        mockMvc.perform(post("/api/offboarding/" + offId + "/transition")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OffboardingTransitionRequest(
                                OffboardingStatus.COMPLETED, offVer5, null, null, null, true
                        ))))
                .andExpect(status().isForbidden());

        // Approve final clearance and complete offboarding
        mockMvc.perform(post("/api/approvals/" + finalAppId + "/approve")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ApprovalDecisionRequest(finalAppVer, "Final HR clearance signed off"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/offboarding/" + offId + "/transition")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new OffboardingTransitionRequest(
                                OffboardingStatus.COMPLETED, offVer5, null, null, null, true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        // Employee record retained with EXITED status
        mockMvc.perform(get("/api/employees/" + emp.getId()).header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lifecycleStatus").value("EXITED"));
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

    private Employee createEmp(Organization org, User user, String code, String name, String email, Employee manager) {
        Employee e = new Employee();
        e.setOrganization(org);
        e.setUser(user);
        e.setEmployeeCode(code);
        e.setFullName(name);
        e.setEmail(email);
        e.setDesignation("Engineer");
        e.setReportingManager(manager);
        e.setJoiningDate(LocalDate.now());
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setLifecycleStatus(EmployeeLifecycleStatus.PRE_ONBOARDING);
        return employeeRepository.save(e);
    }
}
