package com.ticket.system.controller;

import com.ticket.system.classification.ai.client.AiServiceException;
import com.ticket.system.classification.ai.client.AiServiceHttpException;
import com.ticket.system.classification.ai.client.AiServiceInvalidResponseException;
import com.ticket.system.classification.ai.client.AiServiceQuotaException;
import com.ticket.system.classification.ai.client.AiServiceTimeoutException;
import com.ticket.system.classification.ai.client.AiServiceUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;

class TicketClassificationExceptionHandlerTest {

    private final TicketClassificationExceptionHandler handler =
            new TicketClassificationExceptionHandler();

    @Test
    void mapsAiClientExceptionsToSafeProblemDetailsStatuses() {
        assertSafeStatus(new AiServiceUnavailableException("internal detail"),
                HttpStatus.SERVICE_UNAVAILABLE);
        assertSafeStatus(new AiServiceTimeoutException("internal detail"),
                HttpStatus.GATEWAY_TIMEOUT);
        assertSafeStatus(new AiServiceQuotaException("internal detail"),
                HttpStatus.TOO_MANY_REQUESTS);
        assertSafeStatus(new AiServiceInvalidResponseException("internal detail"),
                HttpStatus.BAD_GATEWAY);
        assertSafeStatus(new AiServiceHttpException(503), HttpStatus.BAD_GATEWAY);
        assertSafeStatus(new AiServiceException("internal detail"), HttpStatus.BAD_GATEWAY);
    }

    private void assertSafeStatus(AiServiceException exception, HttpStatus expectedStatus) {
        var response = handler.handleAiServiceException(exception);

        assertEquals(expectedStatus, response.getStatusCode());
        assertNotNull(response.getBody());
        assertFalse(response.getBody().getDetail().contains("internal detail"));
    }
}
