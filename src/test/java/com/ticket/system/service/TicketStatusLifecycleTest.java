package com.ticket.system.service;

import com.ticket.system.dto.UpdateTicketStatusRequest;
import com.ticket.system.dto.TicketResponse;
import com.ticket.system.entity.Ticket;
import com.ticket.system.entity.TicketStatusHistory;
import com.ticket.system.repository.TicketHistoryRepository;
import com.ticket.system.repository.TicketRepository;
import com.ticket.system.repository.TicketStatusHistoryRepository;
import com.ticket.system.service.classification.TicketClassificationCoordinator;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TicketStatusLifecycleTest {

    private TicketRepository ticketRepository;
    private TicketHistoryRepository categoryHistoryRepository;
    private TicketStatusHistoryRepository statusHistoryRepository;
    private TicketService ticketService;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(TicketRepository.class);
        categoryHistoryRepository = mock(TicketHistoryRepository.class);
        statusHistoryRepository = mock(TicketStatusHistoryRepository.class);
        ticketService = new TicketService(
                ticketRepository,
                categoryHistoryRepository,
                statusHistoryRepository,
                mock(TicketClassificationCoordinator.class)
        );
    }

    @Test
    void routedCanMoveToInProgressAndWritesAudit() {
        Ticket ticket = ticketWithStatus("ROUTED");
        when(ticketRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(ticket));
        when(ticketRepository.save(ticket)).thenReturn(ticket);
        when(statusHistoryRepository.save(any(TicketStatusHistory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TicketResponse response = ticketService.updateStatus(
                7L, request("IN_PROGRESS", "Operator A", "Started work")
        );

        assertEquals("IN_PROGRESS", response.getStatus());
        var captor = org.mockito.ArgumentCaptor.forClass(TicketStatusHistory.class);
        verify(statusHistoryRepository).save(captor.capture());
        TicketStatusHistory audit = captor.getValue();
        assertEquals(ticket, audit.getTicket());
        assertEquals("ROUTED", audit.getOldStatus());
        assertEquals("IN_PROGRESS", audit.getNewStatus());
        assertEquals("Operator A", audit.getChangedBy());
        assertEquals("Started work", audit.getNote());
        assertNotNull(audit.getChangedAt());
    }

    @Test
    void inProgressCanMoveToCompletedAndWritesAudit() {
        Ticket ticket = ticketWithStatus("IN_PROGRESS");
        when(ticketRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(ticket));
        when(ticketRepository.save(ticket)).thenReturn(ticket);
        when(statusHistoryRepository.save(any(TicketStatusHistory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        TicketResponse response = ticketService.updateStatus(
                7L, request("COMPLETED", "Operator B", "Work completed")
        );

        assertEquals("COMPLETED", response.getStatus());
        var captor = org.mockito.ArgumentCaptor.forClass(TicketStatusHistory.class);
        verify(statusHistoryRepository).save(captor.capture());
        assertEquals("IN_PROGRESS", captor.getValue().getOldStatus());
        assertEquals("COMPLETED", captor.getValue().getNewStatus());
    }

    @Test
    void routedCannotSkipToCompleted() {
        assertTransitionRejected("ROUTED", "COMPLETED");
    }

    @Test
    void completedCannotMoveBackToInProgress() {
        assertTransitionRejected("COMPLETED", "IN_PROGRESS");
    }

    @Test
    void ticketMustExist() {
        when(ticketRepository.findByIdForUpdate(404L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> ticketService.updateStatus(
                        404L, request("IN_PROGRESS", "Operator", "Started")
                )
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(ticketRepository, never()).save(any(Ticket.class));
        verify(statusHistoryRepository, never()).save(any(TicketStatusHistory.class));
    }

    @Test
    void changedByAndNoteMustNotBeBlank() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            UpdateTicketStatusRequest missingActor = request("IN_PROGRESS", " ", "Started");
            UpdateTicketStatusRequest missingNote = request("IN_PROGRESS", "Operator", " ");

            Set<String> actorViolations = validator.validate(missingActor).stream()
                    .map(violation -> violation.getPropertyPath().toString())
                    .collect(Collectors.toSet());
            Set<String> noteViolations = validator.validate(missingNote).stream()
                    .map(violation -> violation.getPropertyPath().toString())
                    .collect(Collectors.toSet());

            assertTrue(actorViolations.contains("changedBy"));
            assertTrue(noteViolations.contains("note"));
        }
    }

    @Test
    void statusUpdateMethodIsTransactional() throws NoSuchMethodException {
        assertNotNull(TicketService.class
                .getMethod("updateStatus", Long.class, UpdateTicketStatusRequest.class)
                .getAnnotation(Transactional.class));
    }

    private void assertTransitionRejected(String currentStatus, String targetStatus) {
        Ticket ticket = ticketWithStatus(currentStatus);
        when(ticketRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(ticket));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> ticketService.updateStatus(
                        7L, request(targetStatus, "Operator", "Status change")
                )
        );

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(ticketRepository, never()).save(any(Ticket.class));
        verify(statusHistoryRepository, never()).save(any(TicketStatusHistory.class));
    }

    private Ticket ticketWithStatus(String status) {
        Ticket ticket = new Ticket();
        ticket.setId(7L);
        ticket.setTicketCode("TCK-TEST007");
        ticket.setCustomerName("Test Customer");
        ticket.setContent("Test content");
        ticket.setStatus(status);
        return ticket;
    }

    private UpdateTicketStatusRequest request(String status, String changedBy, String note) {
        UpdateTicketStatusRequest request = new UpdateTicketStatusRequest();
        request.setStatus(status);
        request.setChangedBy(changedBy);
        request.setNote(note);
        return request;
    }
}
