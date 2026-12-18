package com.peoplepilot.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.peoplepilot.ai.dto.ChatRequest;
import com.peoplepilot.ai.memory.HrKnowledgeService.IngestKnowledgeRequest;
import com.peoplepilot.ai.orchestrator.AgentExecutionStatus;
import com.peoplepilot.ai.orchestrator.AiServiceClient;
import com.peoplepilot.ai.orchestrator.ToolCallStatus;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.auth.JwtService;
import com.peoplepilot.user.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiCopilotAndRagIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockitoBean
    private AiServiceClient aiServiceClient;

    @Test
    void supportsRagKnowledgeIngestionTenantIsolationAndPrivateChatSessions() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6);
        Organization orgA = createOrg("CopilotA " + s, "copilota-" + s);
        Organization orgB = createOrg("CopilotB " + s, "copilotb-" + s);

        User hrA = createUser(orgA, "hr-" + s + "@ca.io", "HR A", RoleName.HR_ADMIN);
        User empA = createUser(orgA, "emp-" + s + "@ca.io", "Emp A", RoleName.EMPLOYEE);
        User hrB = createUser(orgB, "hr-" + s + "@cb.io", "HR B", RoleName.HR_ADMIN);

        String hrAToken = jwtService.generateAccessToken(new CustomUserDetails(hrA));
        String empAToken = jwtService.generateAccessToken(new CustomUserDetails(empA));
        String hrBToken = jwtService.generateAccessToken(new CustomUserDetails(hrB));

        // EMPLOYEE cannot ingest policies (403); HR_ADMIN can (201)
        IngestKnowledgeRequest policyReq = new IngestKnowledgeRequest(
                "Leave Policy " + s,
                "LEAVE_POLICY",
                "leave.md",
                "Employees receive 20 days of paid annual leave per year."
        );
        mockMvc.perform(post("/api/ai/knowledge")
                        .header("Authorization", "Bearer " + empAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(policyReq)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/ai/knowledge")
                        .header("Authorization", "Bearer " + hrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(policyReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.title").value("Leave Policy " + s));

        // Employee in Org A can search Org A's policy; Org B cannot see it
        mockMvc.perform(get("/api/ai/knowledge/search?query=annual+leave")
                        .header("Authorization", "Bearer " + empAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].title").value("Leave Policy " + s));

        mockMvc.perform(get("/api/ai/knowledge/search?query=annual+leave")
                        .header("Authorization", "Bearer " + hrBToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        // Internal AI tool endpoint retrieves Org A knowledge
        mockMvc.perform(get("/internal/ai/tools/knowledge/search?query=annual+leave")
                        .header("X-AI-Service-Token", "test-ai-service-token-12345")
                        .header("X-Org-Id", orgA.getId().toString())
                        .header("X-User-Id", empA.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].category").value("LEAVE_POLICY"));

        // Copilot chat creates private session & persists execution + tool traces
        when(aiServiceClient.executeWorkflow(any())).thenReturn(new AiServiceClient.AiOrchestrationResult(
                "HR_SUPERVISOR_AGENT",
                AgentExecutionStatus.COMPLETED,
                "{\"intent\":\"POLICY_QA\",\"steps\":[\"HR_KNOWLEDGE_AGENT\"]}",
                "COMPLETED",
                null,
                "Employees receive 20 days of paid annual leave per year. [Source: Leave Policy " + s + "]",
                null,
                List.of(new AiServiceClient.AiToolTrace(
                        "HR_KNOWLEDGE_AGENT",
                        "hr-knowledge-rag",
                        "search_hr_knowledge",
                        Map.of("query", "annual leave"),
                        Map.of("count", 1),
                        ToolCallStatus.SUCCESS,
                        null,
                        5L
                ))
        ));

        MvcResult chatRes = mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer " + empAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ChatRequest(null, "What is our annual leave policy?"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.session.id").isNotEmpty())
                .andExpect(jsonPath("$.data.assistantMessage.senderRole").value("ASSISTANT"))
                .andExpect(jsonPath("$.data.toolCalls[0].toolName").value("search_hr_knowledge"))
                .andReturn();
        String sessionId = objectMapper.readTree(chatRes.getResponse().getContentAsString()).at("/data/session/id").asText();

        // Owner sees own session messages; another user in same org gets 404
        mockMvc.perform(get("/api/ai/sessions/" + sessionId + "/messages")
                        .header("Authorization", "Bearer " + empAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(get("/api/ai/sessions/" + sessionId + "/messages")
                        .header("Authorization", "Bearer " + hrAToken))
                .andExpect(status().isNotFound());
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
}
