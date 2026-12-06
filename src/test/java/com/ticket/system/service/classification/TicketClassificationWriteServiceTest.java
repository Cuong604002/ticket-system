package com.ticket.system.service.classification;

import com.ticket.system.classification.ai.client.AiServiceInvalidResponseException;
import com.ticket.system.classification.ai.dto.AiClassificationResponse;
import com.ticket.system.entity.Ticket;
import com.ticket.system.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TicketClassificationWriteServiceTest {

    private TicketRepository ticketRepository;
    private TicketClassificationWriteService service;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(TicketRepository.class);
        service = new TicketClassificationWriteService(ticketRepository);
    }

    @ParameterizedTest
    @MethodSource("successfulResults")
    void writesCategoryAndExpectedStatusWithoutChangingMatchScore(
            String category,
            boolean abstained,
            String expectedStatus) {
        Ticket ticket = ticket("NEW", "Snapshot content");
        ticket.setMatchScore(0.37);
        when(ticketRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ticket));
        when(ticketRepository.save(ticket)).thenReturn(ticket);

        var response = service.applyResult(
                new TicketClassificationSnapshot(1L, "Snapshot content"),
                response(category, abstained)
        );

        assertEquals(category, response.getCategory());
        assertEquals(expectedStatus, response.getStatus());
        assertEquals(0.37, response.getMatchScore());
        verify(ticketRepository).findByIdForUpdate(1L);
        verify(ticketRepository).save(ticket);
    }

    static Stream<Arguments> successfulResults() {
        return Stream.of(
                Arguments.of("PAYMENT", false, "CLASSIFIED"),
                Arguments.of("ACCOUNT", false, "CLASSIFIED"),
                Arguments.of("TECHNICAL", false, "CLASSIFIED"),
                Arguments.of("UNCATEGORIZED", true, "PENDING_REVIEW")
        );
    }

    @Test
    void missingTicketIsNotFound() {
        when(ticketRepository.findByIdForUpdate(1L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.applyResult(
                        new TicketClassificationSnapshot(1L, "content"),
                        response("PAYMENT", false)
                )
        );
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void changedStatusIsConflictAndNotSaved() {
        when(ticketRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(ticket("PENDING_REVIEW", "content")));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.applyResult(
                        new TicketClassificationSnapshot(1L, "content"),
                        response("PAYMENT", false)
                )
        );
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void changedContentIsConflictAndNotSaved() {
        when(ticketRepository.findByIdForUpdate(1L))
                .thenReturn(Optional.of(ticket("NEW", "new content")));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.applyResult(
                        new TicketClassificationSnapshot(1L, "old content"),
                        response("PAYMENT", false)
                )
        );
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @ParameterizedTest
    @MethodSource("invalidResults")
    void invalidAiResultIsRejectedWithoutSaving(String category, boolean abstained) {
        Ticket ticket = ticket("NEW", "content");
        when(ticketRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(ticket));

        assertThrows(
                AiServiceInvalidResponseException.class,
                () -> service.applyResult(
                        new TicketClassificationSnapshot(1L, "content"),
                        response(category, abstained)
                )
        );
        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    static Stream<Arguments> invalidResults() {
        return Stream.of(
                Arguments.of("PAYMENT", true),
                Arguments.of("UNCATEGORIZED", false),
                Arguments.of("DELIVERY", false)
        );
    }

    @Test
    void applyMethodUsesTransaction() throws NoSuchMethodException {
        var method = TicketClassificationWriteService.class.getMethod(
                "applyResult", TicketClassificationSnapshot.class,
                AiClassificationResponse.class
        );
        assertNotNull(method.getAnnotation(Transactional.class));
    }

    private Ticket ticket(String status, String content) {
        Ticket ticket = new Ticket();
        ticket.setId(1L);
        ticket.setTicketCode("TCK-TEST001");
        ticket.setCustomerName("Synthetic customer");
        ticket.setContent(content);
        ticket.setStatus(status);
        return ticket;
    }

    private AiClassificationResponse response(String category, boolean abstained) {
        return new AiClassificationResponse(
                "request-123", category, 0.99, "test-model", abstained, "Synthetic reason"
        );
    }
}
