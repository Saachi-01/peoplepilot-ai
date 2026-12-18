package com.peoplepilot.ai.orchestrator;

import com.peoplepilot.ai.dto.*;
import com.peoplepilot.ai.dto.ChatResponse.ChatMessageDto;
import com.peoplepilot.ai.dto.ChatResponse.ChatSessionDto;
import com.peoplepilot.ai.guardrails.PromptInjectionGuardrail;
import com.peoplepilot.ai.memory.ChatMessage;
import com.peoplepilot.ai.memory.ChatMessageRepository;
import com.peoplepilot.ai.memory.ChatSession;
import com.peoplepilot.ai.memory.ChatSessionRepository;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.util.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class AiChatService {

    private final ChatSessionRepository sessionRepository;
    private final ChatMessageRepository messageRepository;
    private final AiOrchestratorService orchestratorService;
    private final PromptInjectionGuardrail promptGuardrail;

    public AiChatService(
            ChatSessionRepository sessionRepository,
            ChatMessageRepository messageRepository,
            AiOrchestratorService orchestratorService,
            PromptInjectionGuardrail promptGuardrail
    ) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.orchestratorService = orchestratorService;
        this.promptGuardrail = promptGuardrail;
    }

    public ChatResponse chat(CustomUserDetails caller, ChatRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        String prompt = request.message().trim();
        promptGuardrail.validateSafeInput(prompt);

        ChatSession session = resolveOrCreateSession(orgId, caller.getUserId(), request.sessionId(), prompt);

        ChatMessage userMsg = new ChatMessage();
        userMsg.setOrganizationId(orgId);
        userMsg.setSessionId(session.getId());
        userMsg.setSenderRole("USER");
        userMsg.setContent(prompt);
        userMsg = messageRepository.saveAndFlush(userMsg);

        AgentExecutionDto execution = orchestratorService.executeWorkflow(
                caller,
                new ExecuteAiWorkflowRequest(prompt, null)
        );
        List<AgentToolCallDto> toolCalls = orchestratorService.getExecutionTools(caller, execution.id());

        String replyText = execution.summary() != null && !execution.summary().isBlank()
                ? execution.summary()
                : (execution.errorMessage() != null ? "Execution failed: " + execution.errorMessage() : "Execution completed.");

        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setOrganizationId(orgId);
        assistantMsg.setSessionId(session.getId());
        assistantMsg.setSenderRole("ASSISTANT");
        assistantMsg.setContent(replyText);
        assistantMsg.setExecutionId(execution.id());
        assistantMsg = messageRepository.saveAndFlush(assistantMsg);

        session.setLastMessageAt(Instant.now());
        session = sessionRepository.saveAndFlush(session);

        return new ChatResponse(
                ChatSessionDto.from(session),
                ChatMessageDto.from(userMsg),
                ChatMessageDto.from(assistantMsg),
                execution,
                toolCalls
        );
    }

    @Transactional(readOnly = true)
    public List<ChatSessionDto> listSessions(CustomUserDetails caller) {
        UUID orgId = TenantContext.requireOrganizationId();
        return sessionRepository.findByOrganizationIdAndUserIdOrderByLastMessageAtDesc(orgId, caller.getUserId())
                .stream()
                .map(ChatSessionDto::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ChatMessageDto> getSessionMessages(CustomUserDetails caller, UUID sessionId) {
        UUID orgId = TenantContext.requireOrganizationId();
        ChatSession session = sessionRepository.findByIdAndOrganizationIdAndUserId(sessionId, orgId, caller.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("Chat session not found"));
        return messageRepository.findByOrganizationIdAndSessionIdOrderByCreatedAtAsc(orgId, session.getId())
                .stream()
                .map(ChatMessageDto::from)
                .toList();
    }

    private ChatSession resolveOrCreateSession(UUID orgId, UUID userId, UUID sessionId, String firstPrompt) {
        if (sessionId != null) {
            return sessionRepository.findByIdAndOrganizationIdAndUserId(sessionId, orgId, userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Chat session not found"));
        }
        ChatSession created = new ChatSession();
        created.setOrganizationId(orgId);
        created.setUserId(userId);
        created.setTitle(firstPrompt.length() > 60 ? firstPrompt.substring(0, 57) + "..." : firstPrompt);
        created.setLastMessageAt(Instant.now());
        return sessionRepository.saveAndFlush(created);
    }
}
