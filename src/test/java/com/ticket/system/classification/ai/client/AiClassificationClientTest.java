package com.ticket.system.classification.ai.client;

import com.ticket.system.classification.ai.dto.AiClassificationRequest;
import com.ticket.system.classification.ai.dto.AiClassificationResponse;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class AiClassificationClientTest {

    private static final String ENDPOINT =
            "http://localhost/internal/v1/classifications";
    private static final AiClassificationRequest REQUEST =
            new AiClassificationRequest("request-123", "Synthetic ticket content");

    @ParameterizedTest
    @MethodSource("validResponses")
    void sendsRequestAndParsesValidCategory(
            String category,
            boolean abstained) throws Exception {

        String responseJson = responseJson(
                "request-123", category, 0.92, "gemini-test-model", abstained,
                "A short synthetic reason."
        );
        Fixture fixture = fixture();
        fixture.server().expect(requestTo(ENDPOINT))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json(
                        "{\"requestId\":\"request-123\",\"content\":\"Synthetic ticket content\"}"
                ))
                .andRespond(withStatus(HttpStatus.OK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(responseJson));

        AiClassificationResponse response = fixture.client().classify(REQUEST);

        assertEquals("request-123", response.requestId());
        assertEquals(category, response.category());
        assertEquals(0.92, response.confidenceScore());
        assertEquals("gemini-test-model", response.modelVersion());
        assertEquals(abstained, response.abstained());
        assertEquals("A short synthetic reason.", response.reason());
        fixture.server().verify();
    }

    @Test
    void requestDtoEnforcesRequiredFieldsAndLengthLimits() {
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var validator = validatorFactory.getValidator();
            AiClassificationRequest blank = new AiClassificationRequest(" ", " ");
            AiClassificationRequest tooLongId = new AiClassificationRequest(
                    "i".repeat(129), "content"
            );
            AiClassificationRequest tooLongContent = new AiClassificationRequest(
                    "request-123", "c".repeat(10_001)
            );

            assertFalse(validator.validate(blank).isEmpty());
            assertFalse(validator.validate(tooLongId).isEmpty());
            assertFalse(validator.validate(tooLongContent).isEmpty());
        }
    }

    static Stream<Arguments> validResponses() {
        return Stream.of(
                Arguments.of("PAYMENT", false),
                Arguments.of("ACCOUNT", false),
                Arguments.of("TECHNICAL", false),
                Arguments.of("UNCATEGORIZED", true)
        );
    }

    @ParameterizedTest
    @MethodSource("invalidResponses")
    void rejectsInvalidResponse(String responseJson) {
        Fixture fixture = fixture();
        respondOk(fixture.server(), responseJson);

        assertThrows(
                AiServiceInvalidResponseException.class,
                () -> fixture.client().classify(REQUEST)
        );
        fixture.server().verify();
    }

    @ParameterizedTest
    @MethodSource("jacksonParseFailureResponses")
    void preservesJacksonExceptionCauseWhenResponseParsingFails(String responseJson) {
        Fixture fixture = fixture();
        respondOk(fixture.server(), responseJson);

        AiServiceInvalidResponseException exception = assertThrows(
                AiServiceInvalidResponseException.class,
                () -> fixture.client().classify(REQUEST)
        );
        assertInstanceOf(JacksonException.class, exception.getCause());
        fixture.server().verify();
    }

    static Stream<String> jacksonParseFailureResponses() {
        return Stream.of(
                "not-json",
                responseJson("request-123", "PAYMENT", 0.8, "model", false, "reason")
                        .replace("}", ",\"unexpected\":true}")
        );
    }

    static Stream<String> invalidResponses() {
        return Stream.of(
                "not-json",
                responseJson("different-request", "PAYMENT", 0.8, "model", false, "reason"),
                responseJson("request-123", "payment", 0.8, "model", false, "reason"),
                "{\"requestId\":\"request-123\",\"category\":\"PAYMENT\","
                        + "\"modelVersion\":\"model\",\"abstained\":false,\"reason\":\"reason\"}",
                "{\"requestId\":\"request-123\",\"category\":\"PAYMENT\","
                        + "\"confidenceScore\":0.8,\"modelVersion\":\"model\",\"reason\":\"reason\"}",
                "{\"requestId\":\"request-123\",\"category\":\"PAYMENT\","
                        + "\"confidenceScore\":0.8,\"modelVersion\":\"model\","
                        + "\"abstained\":false}",
                responseJson("request-123", "PAYMENT", -0.01, "model", false, "reason"),
                responseJson("request-123", "PAYMENT", 1.01, "model", false, "reason"),
                responseJson("request-123", "PAYMENT", 0.8, "model", false, " "),
                responseJson("request-123", "PAYMENT", 0.8, " ", false, "reason"),
                responseJson("request-123", "PAYMENT", 0.8, "model", true, "reason"),
                responseJson("request-123", "UNCATEGORIZED", 0.8, "model", false, "reason"),
                responseJson("request-123", "DELIVERY", 0.8, "model", false, "reason"),
                responseJson("request-123", "PAYMENT", 0.8, "model", false, "r".repeat(241)),
                responseJson("request-123", "PAYMENT", 0.8, "model", false, "reason")
                        .replace("}", ",\"unexpected\":true}")
        );
    }

    @ParameterizedTest
    @MethodSource("httpErrors")
    void mapsHttpErrors(int status, Class<? extends AiServiceException> expectedType)
            throws Exception {
        Fixture fixture = fixture();
        fixture.server().expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.valueOf(status))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"detail\":\"synthetic upstream error\"}"));

        AiServiceException exception = assertThrows(
                expectedType,
                () -> fixture.client().classify(REQUEST)
        );
        if (status == 502) {
            assertEquals(502, ((AiServiceHttpException) exception).getStatusCode());
        }
        RestClientResponseException originalException = assertInstanceOf(
                RestClientResponseException.class, exception.getCause()
        );
        assertEquals(status, originalException.getStatusCode().value());
        fixture.server().verify();
    }

    static Stream<Arguments> httpErrors() {
        return Stream.of(
                Arguments.of(429, AiServiceQuotaException.class),
                Arguments.of(502, AiServiceHttpException.class),
                Arguments.of(503, AiServiceUnavailableException.class),
                Arguments.of(504, AiServiceTimeoutException.class),
                Arguments.of(400, AiServiceHttpException.class),
                Arguments.of(401, AiServiceHttpException.class),
                Arguments.of(403, AiServiceHttpException.class),
                Arguments.of(500, AiServiceHttpException.class),
                Arguments.of(404, AiServiceHttpException.class)
        );
    }

    @Test
    void mapsConnectionErrorToUnavailable() {
        Fixture fixture = fixture();
        ResourceAccessException originalException = new ResourceAccessException(
                "synthetic connect failure", new ConnectException("refused")
        );
        fixture.server().expect(requestTo(ENDPOINT))
                .andRespond(request -> {
                    throw originalException;
                });

        AiServiceUnavailableException exception = assertThrows(
                AiServiceUnavailableException.class,
                () -> fixture.client().classify(REQUEST)
        );
        assertSame(originalException, exception.getCause());
        assertInstanceOf(ConnectException.class, exception.getCause().getCause());
    }

    @Test
    void mapsReadTimeoutToTimeout() {
        Fixture fixture = fixture();
        ResourceAccessException originalException = new ResourceAccessException(
                "synthetic timeout", new SocketTimeoutException("timed out")
        );
        fixture.server().expect(requestTo(ENDPOINT))
                .andRespond(request -> {
                    throw originalException;
                });

        AiServiceTimeoutException exception = assertThrows(
                AiServiceTimeoutException.class,
                () -> fixture.client().classify(REQUEST)
        );
        assertSame(originalException, exception.getCause());
        assertInstanceOf(SocketTimeoutException.class, exception.getCause().getCause());
    }

    @Test
    void mapsHttpTimeoutInResourceAccessExceptionToTimeout() {
        HttpTimeoutException httpTimeout = new HttpTimeoutException("synthetic HTTP timeout");
        ResourceAccessException originalException = new ResourceAccessException(
                "synthetic resource access timeout", httpTimeout
        );
        Fixture fixture = fixture();
        fixture.server().expect(requestTo(ENDPOINT))
                .andRespond(request -> {
                    throw originalException;
                });

        AiServiceTimeoutException exception = assertThrows(
                AiServiceTimeoutException.class,
                () -> fixture.client().classify(REQUEST)
        );

        assertSame(originalException, exception.getCause());
    }

    @Test
    void preservesCauseForUnexpectedRestClientException() {
        RestClientException originalCause = new RestClientException(
                "synthetic response extraction failure"
        );
        ClientHttpRequestFactory requestFactory = (uri, method) -> {
            throw originalCause;
        };
        RestClient restClient = RestClient.builder()
                .baseUrl("http://localhost")
                .requestFactory(requestFactory)
                .build();
        AiClassificationClient client = new AiClassificationClient(
                restClient, new ObjectMapper()
        );

        AiServiceException exception = assertThrows(
                AiServiceException.class,
                () -> client.classify(REQUEST)
        );

        assertSame(originalCause, exception.getCause());
    }

    @Test
    void causeCycleDoesNotLoopAndKeepsGenericRestClientException() {
        Throwable first = new Throwable("synthetic first cause");
        Throwable second = new Throwable("synthetic second cause", first);
        first.initCause(second);
        RestClientException originalException = new RestClientException(
                "synthetic cyclic cause chain", first
        );

        AiServiceException exception = assertThrows(
                AiServiceException.class,
                () -> clientFailingWith(originalException).classify(REQUEST)
        );

        assertSame(originalException, exception.getCause());
    }

    @Test
    void mapsSocketTimeoutInRestClientExceptionCauseChainToTimeout() {
        SocketTimeoutException socketTimeout = new SocketTimeoutException("synthetic read timeout");
        RestClientException originalException = new RestClientException(
                "synthetic body extraction failure", new IllegalStateException(socketTimeout)
        );
        AiServiceTimeoutException exception = assertThrows(
                AiServiceTimeoutException.class,
                () -> clientFailingWith(originalException).classify(REQUEST)
        );

        assertSame(originalException, exception.getCause());
        assertSame(socketTimeout, exception.getCause().getCause().getCause());
    }

    @Test
    void mapsHttpTimeoutInRestClientExceptionCauseChainToTimeout() {
        HttpTimeoutException httpTimeout = new HttpTimeoutException("synthetic HTTP timeout");
        RestClientException originalException = new RestClientException(
                "synthetic HTTP response extraction failure", new IllegalStateException(httpTimeout)
        );
        AiServiceTimeoutException exception = assertThrows(
                AiServiceTimeoutException.class,
                () -> clientFailingWith(originalException).classify(REQUEST)
        );

        assertSame(originalException, exception.getCause());
        assertSame(httpTimeout, exception.getCause().getCause().getCause());
    }

    private AiClassificationClient clientFailingWith(RestClientException originalException) {
        ClientHttpRequestFactory requestFactory = (uri, method) -> {
            throw originalException;
        };
        RestClient restClient = RestClient.builder()
                .baseUrl("http://localhost")
                .requestFactory(requestFactory)
                .build();
        return new AiClassificationClient(restClient, new ObjectMapper());
    }

    private void respondOk(MockRestServiceServer server, String body) {
        server.expect(requestTo(ENDPOINT))
                .andRespond(withStatus(HttpStatus.OK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body));
    }

    private Fixture fixture() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        return new Fixture(
                new AiClassificationClient(builder.build(), new ObjectMapper()), server
        );
    }

    private static String responseJson(
            String requestId,
            String category,
            double confidenceScore,
            String modelVersion,
            boolean abstained,
            String reason) {
        return "{\"requestId\":\"" + requestId + "\","
                + "\"category\":\"" + category + "\","
                + "\"confidenceScore\":" + confidenceScore + ","
                + "\"modelVersion\":\"" + modelVersion + "\","
                + "\"abstained\":" + abstained + ","
                + "\"reason\":\"" + reason + "\"}";
    }

    private record Fixture(AiClassificationClient client, MockRestServiceServer server) {
    }
}
