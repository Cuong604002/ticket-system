package com.ticket.system.service;

import com.ticket.system.dto.CreateTicketRequest;
import com.ticket.system.dto.ManualClassificationRequest;
import com.ticket.system.entity.Ticket;
import com.ticket.system.entity.TicketHistory;
import com.ticket.system.exception.ManualReviewConflictException;
import com.ticket.system.exception.TicketNotFoundException;
import com.ticket.system.repository.TicketHistoryRepository;
import com.ticket.system.repository.TicketRepository;
import com.ticket.system.repository.TicketStatusHistoryRepository;
import com.ticket.system.service.classification.TicketClassificationCoordinator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TicketServiceRegressionTest {

    private TicketRepository ticketRepository;
    private TicketHistoryRepository historyRepository;
    private TicketService ticketService;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(TicketRepository.class);
        historyRepository = mock(TicketHistoryRepository.class);
        ticketService = new TicketService(
                ticketRepository,
                historyRepository,
                mock(TicketStatusHistoryRepository.class),
                mock(TicketClassificationCoordinator.class)
        );
    }

    @Test
    void ticketCreationStillCreatesNewTicketWithoutClassification() {
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(invocation -> {
            Ticket ticket = invocation.getArgument(0);
            ticket.setId(21L);
            return ticket;
        });
        CreateTicketRequest request = new CreateTicketRequest();
        request.setCustomerName("Synthetic customer");
        request.setContent("Synthetic content");

        var response = ticketService.createTicket(request);

        assertEquals(21L, response.getId());
        assertTrue(response.getTicketCode().matches("TCK-[A-F0-9]{8}"));
        assertEquals("NEW", response.getStatus());
        assertNull(response.getCategory());
        assertNull(response.getMatchScore());
    }

    @Test
    void ticketListingStillMapsTicketsToResponses() {
        Ticket ticket = ticket("NEW");
        when(ticketRepository.findAll()).thenReturn(List.of(ticket));

        var result = ticketService.getAllTickets();

        assertEquals(1, result.size());
        assertEquals(7L, result.get(0).getId());
        assertEquals("TCK-TEST007", result.get(0).getTicketCode());
        assertEquals("NEW", result.get(0).getStatus());
    }

    @Test
    void manualReviewStillWritesCategoryAuditAndReviewedStatus() {
        Ticket ticket = ticket("PENDING_REVIEW");
        ticket.setMatchScore(0.37);
        when(ticketRepository.findById(7L)).thenReturn(Optional.of(ticket));
        when(ticketRepository.save(ticket)).thenReturn(ticket);
        when(historyRepository.save(any(TicketHistory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ManualClassificationRequest request = new ManualClassificationRequest();
        request.setCategory("ACCOUNT");
        request.setReviewerName("Reviewer");
        request.setNote("Confirmed by staff");

        var response = ticketService.reviewTicket(7L, request);

        assertEquals("ACCOUNT", response.getCategory());
        assertEquals("REVIEWED", response.getStatus());
        assertEquals(0.37, response.getMatchScore());
        var captor = org.mockito.ArgumentCaptor.forClass(TicketHistory.class);
        verify(historyRepository).save(captor.capture());
        assertEquals("UNCATEGORIZED", captor.getValue().getOldCategory());
        assertEquals("ACCOUNT", captor.getValue().getNewCategory());
        assertEquals("Reviewer", captor.getValue().getChangedBy());
        assertEquals("Confirmed by staff", captor.getValue().getNote());
        verify(ticketRepository).save(ticket);
    }

    @Test
    void manualReviewOfMissingTicketFailsWithoutWritingHistoryOrTicket() {
        when(ticketRepository.findById(7L)).thenReturn(Optional.empty());

        assertThrows(
                TicketNotFoundException.class,
                () -> ticketService.reviewTicket(7L, validReviewRequest())
        );

        verify(historyRepository, never()).save(any(TicketHistory.class));
        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    @Test
    void manualReviewOfTicketOutsideQueueConflictsWithoutWritingHistoryOrTicket() {
        when(ticketRepository.findById(7L)).thenReturn(Optional.of(ticket("NEW")));

        assertThrows(
                ManualReviewConflictException.class,
                () -> ticketService.reviewTicket(7L, validReviewRequest())
        );

        verify(historyRepository, never()).save(any(TicketHistory.class));
        verify(ticketRepository, never()).save(any(Ticket.class));
    }

    private ManualClassificationRequest validReviewRequest() {
        ManualClassificationRequest request = new ManualClassificationRequest();
        request.setCategory("PAYMENT");
        request.setReviewerName("Synthetic reviewer");
        request.setNote("Synthetic test note");
        return request;
    }

    private Ticket ticket(String status) {
        Ticket ticket = new Ticket();
        ticket.setId(7L);
        ticket.setTicketCode("TCK-TEST007");
        ticket.setCustomerName("Synthetic customer");
        ticket.setContent("Synthetic content");
        ticket.setCategory("UNCATEGORIZED");
        ticket.setStatus(status);
        return ticket;
    }
}
