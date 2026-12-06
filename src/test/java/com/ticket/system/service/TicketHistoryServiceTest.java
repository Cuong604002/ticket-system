package com.ticket.system.service;

import com.ticket.system.entity.Ticket;
import com.ticket.system.entity.TicketHistory;
import com.ticket.system.entity.TicketStatusHistory;
import com.ticket.system.repository.TicketHistoryRepository;
import com.ticket.system.repository.TicketRepository;
import com.ticket.system.repository.TicketStatusHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TicketHistoryServiceTest {

    private TicketRepository ticketRepository;
    private TicketHistoryRepository categoryHistoryRepository;
    private TicketStatusHistoryRepository statusHistoryRepository;
    private TicketHistoryService service;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(TicketRepository.class);
        categoryHistoryRepository = mock(TicketHistoryRepository.class);
        statusHistoryRepository = mock(TicketStatusHistoryRepository.class);
        service = new TicketHistoryService(
                categoryHistoryRepository,
                ticketRepository,
                statusHistoryRepository
        );
    }

    @Test
    void ticketHistoryCombinesCategoryAndStatusEventsNewestFirst() {
        Ticket ticket = new Ticket();
        ticket.setId(7L);

        TicketHistory categoryEvent = new TicketHistory();
        categoryEvent.setTicket(ticket);
        categoryEvent.setOldCategory("UNCATEGORIZED");
        categoryEvent.setNewCategory("PAYMENT");
        categoryEvent.setChangedBy("Reviewer");
        categoryEvent.setChangedAt(LocalDateTime.parse("2026-01-01T10:00:00"));
        categoryEvent.setNote("Reviewed category");

        TicketStatusHistory statusEvent = new TicketStatusHistory();
        statusEvent.setTicket(ticket);
        statusEvent.setOldStatus("ROUTED");
        statusEvent.setNewStatus("IN_PROGRESS");
        statusEvent.setChangedBy("Operator");
        statusEvent.setChangedAt(LocalDateTime.parse("2026-01-01T11:00:00"));
        statusEvent.setNote("Started work");

        when(ticketRepository.existsById(7L)).thenReturn(true);
        when(categoryHistoryRepository.findByTicket_IdOrderByChangedAtDesc(7L))
                .thenReturn(List.of(categoryEvent));
        when(statusHistoryRepository.findByTicket_IdOrderByChangedAtDesc(7L))
                .thenReturn(List.of(statusEvent));

        var result = service.getHistoryByTicketId(7L);

        assertEquals(2, result.size());
        assertEquals("STATUS", result.get(0).changeType());
        assertEquals("ROUTED", result.get(0).oldStatus());
        assertEquals("IN_PROGRESS", result.get(0).newStatus());
        assertEquals("Operator", result.get(0).changedBy());
        assertEquals("Started work", result.get(0).note());
        assertEquals("CATEGORY", result.get(1).changeType());
        assertEquals("UNCATEGORIZED", result.get(1).oldCategory());
        assertEquals("PAYMENT", result.get(1).newCategory());
    }
}
