package com.peoplepilot.ai.orchestrator;

import com.peoplepilot.ai.dto.*;
import com.peoplepilot.ai.dto.ChatResponse.ChatMessageDto;
import com.peoplepilot.ai.dto.ChatResponse.ChatSessionDto;
import com.peoplepilot.ai.memory.HrKnowledgeService;
import com.peoplepilot.ai.memory.HrKnowledgeService.IngestKnowledgeRequest;
import com.peoplepilot.ai.memory.HrKnowledgeService.KnowledgeDocumentDto;
import com.peoplepilot.ai.memory.HrKnowledgeService.KnowledgeSearchHit;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/ai")
@Tag(name = "AI Orchestration", description = "AI Copilot chat, HR RAG knowledge, agent execution, and observability endpoints")
public class AiController {

    private final AiOrchestratorService orchestratorService;
    private final AiChatService chatService;
    private final HrKnowledgeService knowledgeService;

    public AiController(
            AiOrchestratorService orchestratorService,
            AiChatService chatService,
            HrKnowledgeService knowledgeService
    ) {
        this.orchestratorService = orchestratorService;
        this.chatService = chatService;
        this.knowledgeService = knowledgeService;
    }

    @PostMapping("/chat")
    @Operation(summary = "Send a conversational command or HR policy question to the AI Copilot")
    public ResponseEntity<ApiResponse<ChatResponse>> chat(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody ChatRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(chatService.chat(caller, request)));
    }

    @GetMapping("/sessions")
    @Operation(summary = "List AI Copilot chat sessions for the authenticated user")
    public ResponseEntity<ApiResponse<List<ChatSessionDto>>> listSessions(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(chatService.listSessions(caller)));
    }

    @GetMapping("/sessions/{sessionId}/messages")
    @Operation(summary = "Get messages for a specific chat session owned by the user")
    public ResponseEntity<ApiResponse<List<ChatMessageDto>>> getSessionMessages(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID sessionId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(chatService.getSessionMessages(caller, sessionId)));
    }

    @PostMapping("/knowledge")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    @Operation(summary = "Ingest an approved HR policy document chunk into the organization knowledge base")
    public ResponseEntity<ApiResponse<KnowledgeDocumentDto>> ingestKnowledge(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody IngestKnowledgeRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(knowledgeService.ingestDocument(caller.getUserId(), request)));
    }

    @GetMapping("/knowledge/search")
    @Operation(summary = "Search approved HR policy knowledge chunks within the organization")
    public ResponseEntity<ApiResponse<List<KnowledgeSearchHit>>> searchKnowledge(
            @RequestParam String query,
            @RequestParam(defaultValue = "4") int limit
    ) {
        return ResponseEntity.ok(ApiResponse.ok(knowledgeService.searchApproved(query, limit)));
    }

    @PostMapping("/workflows/execute")
    @Operation(summary = "Execute a natural-language HR workflow via the Supervisor Agent")
    public ResponseEntity<ApiResponse<AgentExecutionDto>> executeWorkflow(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody ExecuteAiWorkflowRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(orchestratorService.executeWorkflow(caller, request)));
    }

    @GetMapping("/agents")
    @Operation(summary = "List registered AI agents and execution counters")
    public ResponseEntity<ApiResponse<List<AgentDescriptorDto>>> listAgents() {
        return ResponseEntity.ok(ApiResponse.ok(orchestratorService.listAgents()));
    }

    @GetMapping("/executions")
    @Operation(summary = "List AI agent executions visible to the authenticated user")
    public ResponseEntity<ApiResponse<List<AgentExecutionDto>>> listExecutions(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(orchestratorService.listExecutions(caller)));
    }

    @GetMapping("/executions/{id}")
    @Operation(summary = "Get a specific AI agent execution")
    public ResponseEntity<ApiResponse<AgentExecutionDto>> getExecution(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(orchestratorService.getExecution(caller, id)));
    }

    @GetMapping("/executions/{id}/tools")
    @Operation(summary = "List tool invocations recorded for an AI execution")
    public ResponseEntity<ApiResponse<List<AgentToolCallDto>>> getExecutionTools(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(orchestratorService.getExecutionTools(caller, id)));
    }
}
