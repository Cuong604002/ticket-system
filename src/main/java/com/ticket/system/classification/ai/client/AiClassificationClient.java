package com.ticket.system.classification.ai.client;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;
import com.ticket.system.classification.ai.dto.AiClassificationRequest;
import com.ticket.system.classification.ai.dto.AiClassificationResponse;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.ResourceAccessException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.net.http.HttpTimeoutException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

public class AiClassificationClient {

    private static final String CLASSIFICATION_PATH = "/internal/v1/classifications";
    private static final Set<String> ALLOWED_CATEGORIES = Set.of(
            "PAYMENT", "ACCOUNT", "TECHNICAL", "UNCATEGORIZED"
    );

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public AiClassificationClient(RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    public AiClassificationResponse classify(AiClassificationRequest request) {
        validateRequest(request);

        String responseBody;
        try {
            responseBody = restClient.post()
                    .uri(CLASSIFICATION_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException exception) {
            throw mapHttpError(exception);
        } catch (ResourceAccessException exception) {
            if (hasCause(exception, SocketTimeoutException.class)
                    || hasCause(exception, HttpTimeoutException.class)) {
                throw new AiServiceTimeoutException(
                        "AI Service request timed out.", exception
                );
            }
            if (hasCause(exception, ConnectException.class)
                    || hasCause(exception, UnknownHostException.class)) {
                throw new AiServiceUnavailableException(
                        "AI Service could not be reached.", exception
                );
            }
            throw new AiServiceUnavailableException(
                    "AI Service is unavailable due to a connection error.", exception
            );
        } catch (RestClientException exception) {
            if (hasCause(exception, SocketTimeoutException.class)
                    || hasCause(exception, HttpTimeoutException.class)) {
                throw new AiServiceTimeoutException(
                        "AI Service request timed out.", exception
                );
            }
            throw new AiServiceException("AI Service request failed.", exception);
        }

        if (responseBody == null || responseBody.isBlank()) {
            throw new AiServiceInvalidResponseException(
                    "AI Service returned an empty response."
            );
        }

        AiClassificationResponse response;
        try {
            response = objectMapper.readerFor(AiClassificationResponse.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(responseBody);
        } catch (JacksonException exception) {
            throw new AiServiceInvalidResponseException(
                    "AI Service returned an invalid response body.", exception
            );
        }

        validateResponse(request, response);
        return response;
    }

    private AiServiceException mapHttpError(RestClientResponseException exception) {
        int statusCode = exception.getStatusCode().value();
        return switch (statusCode) {
            case 429 -> new AiServiceQuotaException(
                    "AI Service quota or rate limit was reached.", exception
            );
            case 502 -> new AiServiceHttpException(502, exception);
            case 503 -> new AiServiceUnavailableException(
                    "AI Service is temporarily unavailable.", exception
            );
            case 504 -> new AiServiceTimeoutException(
                    "AI Service timed out.", exception
            );
            default -> new AiServiceHttpException(statusCode, exception);
        };
    }

    private void validateResponse(
            AiClassificationRequest request,
            AiClassificationResponse response) {

        if (response == null
                || isBlank(response.requestId())
                || response.requestId().length() > 128
                || isBlank(response.category())
                || response.confidenceScore() == null
                || response.abstained() == null
                || isBlank(response.modelVersion())
                || isBlank(response.reason())
                || response.reason().length() > 240) {
            throw new AiServiceInvalidResponseException(
                    "AI Service response is missing or has invalid required fields."
            );
        }

        if (!request.requestId().equals(response.requestId())) {
            throw new AiServiceInvalidResponseException(
                    "AI Service response requestId does not match the request."
            );
        }
        if (!ALLOWED_CATEGORIES.contains(response.category())) {
            throw new AiServiceInvalidResponseException(
                    "AI Service response contains an unsupported category."
            );
        }
        if (!Double.isFinite(response.confidenceScore())
                || response.confidenceScore() < 0
                || response.confidenceScore() > 1) {
            throw new AiServiceInvalidResponseException(
                    "AI Service response confidenceScore is outside the allowed range."
            );
        }

        boolean expectedAbstained = "UNCATEGORIZED".equals(response.category());
        if (response.abstained() != expectedAbstained) {
            throw new AiServiceInvalidResponseException(
                    "AI Service response category and abstained flag are inconsistent."
            );
        }
    }

    private boolean hasCause(Throwable throwable, Class<? extends Throwable> type) {
        Throwable current = throwable;
        Set<Throwable> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        while (current != null && visited.add(current)) {
            if (type.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void validateRequest(AiClassificationRequest request) {
        if (request == null
                || isBlank(request.requestId())
                || request.requestId().length() > 128
                || isBlank(request.content())
                || request.content().length() > 10_000) {
            throw new IllegalArgumentException(
                    "AI classification request has invalid requestId or content."
            );
        }
    }
}
