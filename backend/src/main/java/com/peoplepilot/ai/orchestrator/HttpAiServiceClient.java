package com.peoplepilot.ai.orchestrator;

import com.peoplepilot.common.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Component
public class HttpAiServiceClient implements AiServiceClient {

    private static final Logger log = LoggerFactory.getLogger(HttpAiServiceClient.class);

    private final RestClient restClient;
    private final String serviceToken;

    public HttpAiServiceClient(
            @Value("${peoplepilot.ai.service-url:http://localhost:8001}") String serviceUrl,
            @Value("${peoplepilot.ai.service-token:}") String serviceToken,
            @Value("${peoplepilot.ai.timeout-ms:15000}") int timeoutMs
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(Math.min(timeoutMs, 5000)));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));

        this.restClient = RestClient.builder()
                .baseUrl(serviceUrl)
                .requestFactory(factory)
                .build();
        this.serviceToken = serviceToken;
    }

    @Override
    public AiOrchestrationResult executeWorkflow(AiOrchestrationCommand command) {
        if (serviceToken == null || serviceToken.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_SERVICE_UNCONFIGURED", "AI_SERVICE_TOKEN is not configured");
        }
        try {
            AiOrchestrationResult result = restClient.post()
                    .uri("/v1/workflows/execute")
                    .header("X-AI-Service-Token", serviceToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(command)
                    .retrieve()
                    .body(AiOrchestrationResult.class);
            if (result == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "AI_EMPTY_RESPONSE", "AI orchestration service returned an empty response");
            }
            return result;
        } catch (ResourceAccessException ex) {
            log.error("AI service timeout or connection failure for executionId={}", command.executionId(), ex);
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, "AI_SERVICE_TIMEOUT", "AI orchestration service timed out or is unavailable");
        }
    }
}
