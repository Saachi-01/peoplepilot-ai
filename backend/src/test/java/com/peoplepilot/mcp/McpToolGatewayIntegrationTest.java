package com.peoplepilot.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.peoplepilot.ai.orchestrator.InternalMcpToolController;
import com.peoplepilot.approvals.ApprovalActionType;
import com.peoplepilot.approvals.dto.ApprovalDecisionRequest;
import com.peoplepilot.approvals.dto.CreateApprovalRequest;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.auth.JwtService;
import com.peoplepilot.employee.*;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class McpToolGatewayIntegrationTest {

    private static final String MCP_TOKEN = "test-mcp-service-token-12345";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @Test
    void enforcesMcpClientAuthRbacIdempotencyAndApprovalGates() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6);
        Organization orgA = createOrg("McpA " + s, "mcpa-" + s);
        Organization orgB = createOrg("McpB " + s, "mcpb-" + s);

        User hrA = createUser(orgA, "hr-" + s + "@ma.io", "HR A", RoleName.HR_ADMIN);
        User empA = createUser(orgA, "emp-" + s + "@ma.io", "Emp A", RoleName.EMPLOYEE);
        User hrB = createUser(orgB, "hr-" + s + "@mb.io", "HR B", RoleName.HR_ADMIN);

        Employee employee = createEmp(orgA, empA, "EMP-M1", "Dev One", "dev1-" + s + "@ma.io");
        String hrAToken = jwtService.generateAccessToken(new CustomUserDetails(hrA));

        // Invalid MCP auth rejected (401)
        mockMvc.perform(get("/internal/mcp/hr/employees/search")
                        .header("X-MCP-Auth", "bad-mcp-token")
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", hrA.getId().toString()))
                .andExpect(status().isUnauthorized());

        // EMPLOYEE role cannot create IT tickets or calendar events through MCP (403)
        mockMvc.perform(post("/internal/mcp/it/tickets")
                        .header("X-MCP-Auth", MCP_TOKEN)
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", empA.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new InternalMcpToolController.ItTicketRequest(
                                employee.getId(), "ONBOARDING", null, "LAPTOP", "{}", "idemp-unauth"
                        ))))
                .andExpect(status().isForbidden());

        // IT ticket idempotency key prevents duplicates
        String ticketPayload = objectMapper.writeValueAsString(new InternalMcpToolController.ItTicketRequest(
                employee.getId(), "OFFBOARDING", null, "ACCOUNT_DEACTIVATION", "{\"reason\":\"exit\"}", "deact-key-" + s
        ));
        MvcResult t1 = mockMvc.perform(post("/internal/mcp/it/tickets")
                        .header("X-MCP-Auth", MCP_TOKEN)
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", hrA.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("AWAITING_APPROVAL"))
                .andReturn();
        String ticketId1 = objectMapper.readTree(t1.getResponse().getContentAsString()).at("/data/id").asText();

        MvcResult t2 = mockMvc.perform(post("/internal/mcp/it/tickets")
                        .header("X-MCP-Auth", MCP_TOKEN)
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", hrA.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketPayload))
                .andExpect(status().isCreated())
                .andReturn();
        String ticketId2 = objectMapper.readTree(t2.getResponse().getContentAsString()).at("/data/id").asText();
        assertThat(ticketId2).isEqualTo(ticketId1);

        // Cross-tenant isolation: Org B cannot read Org A's ticket
        mockMvc.perform(get("/internal/mcp/it/tickets/" + ticketId1)
                        .header("X-MCP-Auth", MCP_TOKEN)
                        .header("X-Org-Id", orgB.getId().toString())
                        .header("X-User-Id", hrB.getId().toString()))
                .andExpect(status().isNotFound());

        // Sending external email via MCP is blocked without APPROVED EXTERNAL_EMAIL_SEND approval (403)
        String emailPayload = objectMapper.writeValueAsString(new InternalMcpToolController.EmailToolRequest(
                "candidate@example.com", "WELCOME_EMAIL", Map.of("employeeName", "Dev One"), employee.getId(), "send-email-" + s
        ));
        mockMvc.perform(post("/internal/mcp/email/send")
                        .header("X-MCP-Auth", MCP_TOKEN)
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", hrA.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(emailPayload))
                .andExpect(status().isForbidden());

        // Request & approve EXTERNAL_EMAIL_SEND -> send succeeds
        MvcResult appRes = mockMvc.perform(post("/api/approvals")
                        .header("Authorization", "Bearer " + hrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CreateApprovalRequest(
                                ApprovalActionType.EXTERNAL_EMAIL_SEND, "EMPLOYEE", employee.getId(),
                                null, null, "Approve external welcome email", null
                        ))))
                .andExpect(status().isCreated()).andReturn();
        JsonNode appNode = objectMapper.readTree(appRes.getResponse().getContentAsString()).at("/data");

        mockMvc.perform(post("/api/approvals/" + appNode.get("id").asText() + "/approve")
                        .header("Authorization", "Bearer " + hrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ApprovalDecisionRequest(appNode.get("version").asLong(), "OK"))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/internal/mcp/email/send")
                        .header("X-MCP-Auth", MCP_TOKEN)
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", hrA.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(emailPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SENT_DEMO"));

        // Calendar MCP create & availability
        mockMvc.perform(get("/internal/mcp/calendar/availability?date=2026-12-28")
                        .header("X-MCP-Auth", MCP_TOKEN)
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", hrA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        mockMvc.perform(post("/internal/mcp/calendar/events")
                        .header("X-MCP-Auth", MCP_TOKEN)
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", hrA.getId().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new InternalMcpToolController.CalendarCreateRequest(
                                "Day-1 Orientation", "2026-12-28T10:00:00Z", 45, List.of("hr@ma.io"), "cal-" + s
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.providerMode").value("MOCK_DEMO_CALENDAR"));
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
        e.setDesignation("Developer");
        e.setJoiningDate(LocalDate.now());
        e.setEmploymentType(EmploymentType.FULL_TIME);
        e.setLifecycleStatus(EmployeeLifecycleStatus.ACTIVE);
        return employeeRepository.save(e);
    }
}
