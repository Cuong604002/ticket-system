package com.ticket.system.classification.ai.client;

import com.ticket.system.classification.ai.config.AiServiceConfiguration;
import com.ticket.system.classification.ai.dto.AiClassificationRequest;
import com.ticket.system.classification.ai.dto.AiClassificationResponse;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiClassificationClientHttpIntegrationTest {

    private static final String REQUEST_ID = "http-test-request-001";
    private static final String SYNTHETIC_CONTENT = "Synthetic checkout payment issue.";

    private MockWebServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = new MockWebServer();
        server.start(InetAddress.getByName("127.0.0.1"), 0);
    }

    @AfterEach
    void stopServer() throws IOException {
        if (server != null) {
            server.shutdown();
        }
    }

    @Test
    void postsJsonOverLoopbackSocketAndDeserializesResponse() throws Exception {
        server.enqueue(jsonResponse(
                200,
                "{\"requestId\":\"" + REQUEST_ID + "\",\"category\":\"PAYMENT\","
                        + "\"confidenceScore\":0.91,\"modelVersion\":\"synthetic-model\","
                        + "\"abstained\":false,\"reason\":\"Synthetic response.\"}"
        ));

        try (ClientFixture fixture = clientFixture("35s")) {
            AiClassificationResponse response = fixture.client().classify(
                    new AiClassificationRequest(REQUEST_ID, SYNTHETIC_CONTENT)
            );

            assertEquals(REQUEST_ID, response.requestId());
            assertEquals("PAYMENT", response.category());
            assertEquals(0.91, response.confidenceScore());
            assertEquals("synthetic-model", response.modelVersion());
            assertEquals(false, response.abstained());
            assertEquals("Synthetic response.", response.reason());

            RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
            assertNotNull(request);
            assertEquals("POST", request.getMethod());
            assertEquals("/internal/v1/classifications", request.getPath());
            assertTrue(request.getHeader("Content-Type").startsWith("application/json"));
            assertTrue(request.getHeader("Accept").contains("application/json"));
            assertEquals(
                    "{\"requestId\":\"" + REQUEST_ID + "\",\"content\":\""
                            + SYNTHETIC_CONTENT + "\"}",
                    request.getBody().readUtf8()
            );
        }
    }

    @Test
    void mapsHttp429ToQuotaException() {
        assertHttpError(429, AiServiceQuotaException.class);
    }

    @Test
    void mapsHttp502ToExistingHttpException() {
        server.enqueue(errorResponse(502));
        try (ClientFixture fixture = clientFixture("35s")) {
            AiServiceHttpException exception = assertThrows(
                    AiServiceHttpException.class,
                    () -> fixture.client().classify(request())
            );
            assertEquals(502, exception.getStatusCode());
            RestClientResponseException originalException = assertInstanceOf(
                    RestClientResponseException.class, exception.getCause()
            );
            assertEquals(502, originalException.getStatusCode().value());
        }
    }

    @Test
    void mapsHttp503ToUnavailableException() {
        assertHttpError(503, AiServiceUnavailableException.class);
    }

    @Test
    void mapsHttp504ToTimeoutException() {
        assertHttpError(504, AiServiceTimeoutException.class);
    }

    @Test
    void mapsInvalidJsonResponseToInvalidResponseException() {
        server.enqueue(jsonResponse(200, "{not-valid-json"));
        try (ClientFixture fixture = clientFixture("35s")) {
            AiServiceInvalidResponseException exception = assertThrows(
                    AiServiceInvalidResponseException.class,
                    () -> fixture.client().classify(request())
            );
            assertInstanceOf(JacksonException.class, exception.getCause());
        }
    }

    @Test
    void mapsReadTimeoutFromDelayedHttpSocketResponse() throws Exception {
        server.enqueue(jsonResponse(200,
                        "{\"requestId\":\"" + REQUEST_ID + "\",\"category\":\"PAYMENT\","
                                + "\"confidenceScore\":0.91,\"modelVersion\":\"synthetic-model\","
                                + "\"abstained\":false,\"reason\":\"Synthetic response.\"}")
                .setBodyDelay(1, TimeUnit.SECONDS));

        try (ClientFixture fixture = clientFixture("200ms")) {
            AiServiceException exception = assertThrows(
                    AiServiceException.class,
                    () -> fixture.client().classify(request())
            );

            RecordedRequest request = server.takeRequest(2, TimeUnit.SECONDS);
            assertNotNull(request, "The request must reach the local HTTP server before timing out.");
            assertEquals("/internal/v1/classifications", request.getPath());
            assertTrue(
                    exception instanceof AiServiceTimeoutException,
                    () -> "Expected AiServiceTimeoutException; observed chain: "
                            + exceptionChain(exception)
            );
            assertTrue(exception.getCause() instanceof RestClientException);
            assertTrue(hasCause(exception, SocketTimeoutException.class));
        }
    }

    private static boolean hasCause(Throwable exception, Class<? extends Throwable> expectedType) {
        Throwable current = exception;
        while (current != null) {
            if (expectedType.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String exceptionChain(Throwable exception) {
        StringBuilder chain = new StringBuilder();
        Throwable current = exception;
        while (current != null) {
            if (!chain.isEmpty()) {
                chain.append(" -> ");
            }
            chain.append(current.getClass().getName())
                    .append(": ")
                    .append(current.getMessage());
            current = current.getCause();
        }
        return chain.toString();
    }

    private void assertHttpError(
            int status,
            Class<? extends AiServiceException> expectedException) {
        server.enqueue(errorResponse(status));
        try (ClientFixture fixture = clientFixture("35s")) {
            AiServiceException exception = assertThrows(
                    expectedException,
                    () -> fixture.client().classify(request())
            );
            RestClientResponseException originalException = assertInstanceOf(
                    RestClientResponseException.class, exception.getCause()
            );
            assertEquals(status, originalException.getStatusCode().value());
        }
    }

    private ClientFixture clientFixture(String readTimeout) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource(
                "mockWebServerAiService",
                Map.of(
                        "ai.service.base-url", server.url("/").toString(),
                        "ai.service.connect-timeout", "2s",
                        "ai.service.read-timeout", readTimeout
                )
        ));
        context.register(AiServiceConfiguration.class, TestObjectMapperConfiguration.class);
        context.refresh();
        return new ClientFixture(context, context.getBean(AiClassificationClient.class));
    }

    private static MockResponse jsonResponse(int status, String body) {
        return new MockResponse()
                .setResponseCode(status)
                .setHeader("Content-Type", "application/json")
                .setBody(body);
    }

    private static MockResponse errorResponse(int status) {
        return jsonResponse(status, "{\"detail\":\"synthetic upstream error\"}");
    }

    private static AiClassificationRequest request() {
        return new AiClassificationRequest(REQUEST_ID, SYNTHETIC_CONTENT);
    }

    @Configuration(proxyBeanMethods = false)
    static class TestObjectMapperConfiguration {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    private record ClientFixture(
            AnnotationConfigApplicationContext context,
            AiClassificationClient client) implements AutoCloseable {
        @Override
        public void close() {
            context.close();
        }
    }
}
