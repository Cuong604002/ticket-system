package com.ticket.system.service.classification;

import com.ticket.system.classification.ai.client.AiClassificationClient;
import com.ticket.system.classification.ai.client.AiServiceQuotaException;
import com.ticket.system.classification.ai.client.AiServiceTimeoutException;
import com.ticket.system.classification.ai.client.AiServiceUnavailableException;
import com.ticket.system.classification.ai.client.AiServiceInvalidResponseException;
import com.ticket.system.classification.ai.dto.AiClassificationRequest;
import com.ticket.system.classification.ai.dto.AiClassificationResponse;
import com.ticket.system.dto.TicketResponse;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TicketClassificationCoordinatorTest {

    @Test
    void coordinatorAndTicketServiceDoNotHoldTransactionAcrossAiCall()
            throws NoSuchMethodException {
        assertNull(TicketClassificationCoordinator.class
                .getMethod("classify", Long.class)
                .getAnnotation(Transactional.class));
        assertNull(com.ticket.system.service.TicketService.class
                .getMethod("classifyTicket", Long.class)
                .getAnnotation(Transactional.class));
    }

    @Test
    void createsRequestIdSendsSnapshotAndWritesOnlyAfterAiReturns() {
        TicketClassificationReadService readService = mock(TicketClassificationReadService.class);
        TicketClassificationWriteService writeService = mock(TicketClassificationWriteService.class);
        AiClassificationClient aiClient = mock(AiClassificationClient.class);
        TicketClassificationSnapshot snapshot =
                new TicketClassificationSnapshot(12L, "Synthetic ticket content");
        when(readService.loadSnapshot(12L)).thenReturn(snapshot);
        when(aiClient.classify(any(AiClassificationRequest.class))).thenAnswer(invocation -> {
            AiClassificationRequest request = invocation.getArgument(0);
            return new AiClassificationResponse(
                    request.requestId(), "PAYMENT", 0.91, "test-model", false,
                    "Synthetic reason"
            );
        });
        TicketResponse expected = new TicketResponse(
                12L, "TCK-TEST012", "Synthetic", "Synthetic ticket content", "CLASSIFIED",
                "PAYMENT", null, null, null, null
        );
        when(writeService.applyResult(eq(snapshot), any(AiClassificationResponse.class)))
                .thenReturn(expected);

        TicketClassificationCoordinator coordinator = new TicketClassificationCoordinator(
                readService, writeService, aiClient
        );
        TicketResponse result = coordinator.classify(12L);

        assertSame(expected, result);
        var requestCaptor = org.mockito.ArgumentCaptor.forClass(AiClassificationRequest.class);
        verify(aiClient).classify(requestCaptor.capture());
        assertEquals("Synthetic ticket content", requestCaptor.getValue().content());
        assertNotNull(requestCaptor.getValue().requestId());
        assertTrue(requestCaptor.getValue().requestId().length() <= 128);
        verify(writeService).applyResult(eq(snapshot), any(AiClassificationResponse.class));
    }

    @Test
    void aiFailureDoesNotCallWriteService() {
        TicketClassificationReadService readService = mock(TicketClassificationReadService.class);
        TicketClassificationWriteService writeService = mock(TicketClassificationWriteService.class);
        AiClassificationClient aiClient = mock(AiClassificationClient.class);
        when(readService.loadSnapshot(12L)).thenReturn(
                new TicketClassificationSnapshot(12L, "Synthetic content")
        );
        when(aiClient.classify(any(AiClassificationRequest.class)))
                .thenThrow(new AiServiceTimeoutException("synthetic timeout"));

        TicketClassificationCoordinator coordinator = new TicketClassificationCoordinator(
                readService, writeService, aiClient
        );

        assertThrows(AiServiceTimeoutException.class, () -> coordinator.classify(12L));
        verify(writeService, never()).applyResult(any(), any());
    }

    @Test
    void nonNewTicketIsRejectedBeforeCallingAi() {
        TicketClassificationReadService readService = mock(TicketClassificationReadService.class);
        TicketClassificationWriteService writeService = mock(TicketClassificationWriteService.class);
        AiClassificationClient aiClient = mock(AiClassificationClient.class);
        when(readService.loadSnapshot(12L)).thenThrow(
                new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT
                )
        );

        TicketClassificationCoordinator coordinator = new TicketClassificationCoordinator(
                readService, writeService, aiClient
        );

        assertThrows(
                org.springframework.web.server.ResponseStatusException.class,
                () -> coordinator.classify(12L)
        );
        verifyNoInteractions(aiClient, writeService);
    }

    @Test
    void providerErrorsDoNotCallWriteService() {
        for (RuntimeException failure : new RuntimeException[]{
                new AiServiceUnavailableException("synthetic connection failure"),
                new AiServiceTimeoutException("synthetic timeout"),
                new AiServiceQuotaException("synthetic quota"),
                new AiServiceInvalidResponseException("synthetic invalid response")
        }) {
            TicketClassificationReadService readService =
                    mock(TicketClassificationReadService.class);
            TicketClassificationWriteService writeService =
                    mock(TicketClassificationWriteService.class);
            AiClassificationClient aiClient = mock(AiClassificationClient.class);
            when(readService.loadSnapshot(12L)).thenReturn(
                    new TicketClassificationSnapshot(12L, "Synthetic content")
            );
            when(aiClient.classify(any(AiClassificationRequest.class))).thenThrow(failure);
            TicketClassificationCoordinator coordinator = new TicketClassificationCoordinator(
                    readService, writeService, aiClient
            );

            assertThrows(RuntimeException.class, () -> coordinator.classify(12L));
            verify(writeService, never()).applyResult(any(), any());
        }
    }
}
