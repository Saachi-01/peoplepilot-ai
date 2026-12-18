package com.peoplepilot.ai.guardrails;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Redacts sensitive secrets and personal identifiers before persisting AI tool call metadata or logs.
 */
public final class PiiRedactionUtil {

    private static final Set<String> SENSITIVE_KEYS = Set.of(
            "password", "passwordhash", "secret", "token", "apikey", "api_key",
            "accesstoken", "refreshtoken", "ssn", "aadhaar", "pan", "phone", "bankaccount"
    );

    private static final Pattern EMAIL_PATTERN = Pattern.compile("([A-Za-z0-9._%+-]{2})[A-Za-z0-9._%+-]*@([A-Za-z0-9.-]+)");
    private static final Pattern PHONE_PATTERN = Pattern.compile("\\+?\\d[\\d\\s-]{7,}\\d");

    private PiiRedactionUtil() {
    }

    public static Map<String, Object> redactMap(Map<String, Object> input) {
        if (input == null) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            String keyLower = entry.getKey().toLowerCase().replaceAll("[^a-z0-9_]", "");
            if (SENSITIVE_KEYS.contains(keyLower)) {
                result.put(entry.getKey(), "[REDACTED]");
            } else if (entry.getValue() instanceof String s) {
                result.put(entry.getKey(), redactString(s));
            } else {
                result.put(entry.getKey(), entry.getValue());
            }
        }
        return result;
    }

    public static String redactString(String text) {
        if (text == null) {
            return null;
        }
        String masked = EMAIL_PATTERN.matcher(text).replaceAll("$1***@$2");
        return PHONE_PATTERN.matcher(masked).replaceAll("[REDACTED_PHONE]");
    }
}
