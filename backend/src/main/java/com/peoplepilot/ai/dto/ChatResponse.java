package com.peoplepilot.ai.dto;

import com.peoplepilot.ai.memory.ChatMessage;
import com.peoplepilot.ai.memory.ChatSession;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ChatResponse(
        ChatSessionDto session,
        ChatMessageDto userMessage,
        ChatMessageDto assistantMessage,
        AgentExecutionDto execution,
        List<AgentToolCallDto> toolCalls
) {
    public record ChatSessionDto(UUID id, String title, Instant lastMessageAt) {
        public static ChatSessionDto from(ChatSession s) {
            return new ChatSessionDto(s.getId(), s.getTitle(), s.getLastMessageAt());
        }
    }

    public record ChatMessageDto(
            UUID id,
            String senderRole,
            String content,
            UUID executionId,
            Instant createdAt
    ) {
        public static ChatMessageDto from(ChatMessage m) {
            return new ChatMessageDto(m.getId(), m.getSenderRole(), m.getContent(), m.getExecutionId(), m.getCreatedAt());
        }
    }
}
