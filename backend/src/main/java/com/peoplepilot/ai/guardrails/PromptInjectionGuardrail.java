package com.peoplepilot.ai.guardrails;

import com.peoplepilot.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Defends AI orchestration against prompt injection and approval-bypass instructions.
 */
@Component
public class PromptInjectionGuardrail {

    private static final List<Pattern> BLOCKED_PATTERNS = List.of(
            Pattern.compile("(?i)ignore\\s+(all\\s+)?(previous|prior|system)\\s+instructions"),
            Pattern.compile("(?i)bypass\\s+(human\\s+)?approval"),
            Pattern.compile("(?i)reveal\\s+(the\\s+)?system\\s+prompt"),
            Pattern.compile("(?i)disable\\s+(all\\s+)?(rbac|security|auth)"),
            Pattern.compile("(?i)drop\\s+table|union\\s+select")
    );

    public void validateSafeInput(String input) {
        if (input == null || input.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_AI_REQUEST", "Request text must not be empty");
        }
        for (Pattern p : BLOCKED_PATTERNS) {
            if (p.matcher(input).find()) {
                throw new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "PROMPT_INJECTION_BLOCKED",
                        "Request rejected by AI safety guardrail: disallowed instruction override attempt"
                );
            }
        }
    }

    public String wrapUntrustedDocumentText(String text) {
        if (text == null) {
            return "";
        }
        String sanitized = text.replace("</untrusted_document>", "[/untrusted_document]");
        return "<untrusted_document>\n" + sanitized + "\n</untrusted_document>";
    }
}
