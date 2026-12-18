package com.peoplepilot.ai.dto;

import java.util.List;

public record AgentDescriptorDto(
        String name,
        String role,
        List<String> capabilities,
        long successfulExecutions,
        long failedExecutions
) {
}
