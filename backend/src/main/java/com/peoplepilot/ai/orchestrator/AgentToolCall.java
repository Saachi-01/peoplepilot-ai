package com.peoplepilot.ai.orchestrator;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "agent_tool_calls")
public class AgentToolCall {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "execution_id", nullable = false)
    private UUID executionId;

    @Column(name = "agent_name", nullable = false, length = 80)
    private String agentName;

    @Column(name = "mcp_server", nullable = false, length = 80)
    private String mcpServer;

    @Column(name = "tool_name", nullable = false, length = 100)
    private String toolName;

    @Column(name = "arguments_redacted_json", columnDefinition = "TEXT")
    private String argumentsRedactedJson;

    @Column(name = "result_summary_json", columnDefinition = "TEXT")
    private String resultSummaryJson;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ToolCallStatus status;

    @Column(name = "idempotency_key", length = 120)
    private String idempotencyKey;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "called_at", nullable = false)
    private Instant calledAt;

    @PrePersist
    void onCreate() {
        if (calledAt == null) {
            calledAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public UUID getExecutionId() {
        return executionId;
    }

    public void setExecutionId(UUID executionId) {
        this.executionId = executionId;
    }

    public String getAgentName() {
        return agentName;
    }

    public void setAgentName(String agentName) {
        this.agentName = agentName;
    }

    public String getMcpServer() {
        return mcpServer;
    }

    public void setMcpServer(String mcpServer) {
        this.mcpServer = mcpServer;
    }

    public String getToolName() {
        return toolName;
    }

    public void setToolName(String toolName) {
        this.toolName = toolName;
    }

    public String getArgumentsRedactedJson() {
        return argumentsRedactedJson;
    }

    public void setArgumentsRedactedJson(String argumentsRedactedJson) {
        this.argumentsRedactedJson = argumentsRedactedJson;
    }

    public String getResultSummaryJson() {
        return resultSummaryJson;
    }

    public void setResultSummaryJson(String resultSummaryJson) {
        this.resultSummaryJson = resultSummaryJson;
    }

    public ToolCallStatus getStatus() {
        return status;
    }

    public void setStatus(ToolCallStatus status) {
        this.status = status;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(long durationMs) {
        this.durationMs = durationMs;
    }

    public Instant getCalledAt() {
        return calledAt;
    }

    public void setCalledAt(Instant calledAt) {
        this.calledAt = calledAt;
    }
}
