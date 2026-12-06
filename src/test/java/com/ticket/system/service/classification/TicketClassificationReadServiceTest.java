package com.ticket.system.service.classification;

import com.ticket.system.entity.Ticket;
import com.ticket.system.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TicketClassificationReadServiceTest {

    private TicketRepository ticketRepository;
    private TicketClassificationReadService service;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(TicketRepository.class);
        service = new TicketClassificationReadService(ticketRepository);
    }

    @Test
    void loadsImmutableSnapshotForNewTicket() {
        Ticket ticket = ticket("NEW", "Synthetic content");
        when(ticketRepository.findById(1L)).thenReturn(Optional.of(ticket));

        TicketClassificationSnapshot snapshot = service.loadSnapshot(1L);

        assertEquals(1L, snapshot.ticketId());
        assertEquals("Synthetic content", snapshot.content());
    }

    @Test
    void rejectsMissingTicketAsNotFound() {
        when(ticketRepository.findById(1L)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.loadSnapshot(1L)
        );
        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void rejectsTicketThatIsNotNewAsConflict() {
        when(ticketRepository.findById(1L))
                .thenReturn(Optional.of(ticket("CLASSIFIED", "Synthetic content")));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.loadSnapshot(1L)
        );
        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
    }

    @Test
    void readMethodUsesShortReadOnlyTransaction() throws NoSuchMethodException {
        var method = TicketClassificationReadService.class
                .getMethod("loadSnapshot", Long.class);
        Transactional transactional = method.getAnnotation(Transactional.class);

        assertNotNull(transactional);
        assertTrue(transactional.readOnly());
    }

    static Ticket ticket(String status, String content) {
        Ticket ticket = new Ticket();
        ticket.setId(1L);
        ticket.setTicketCode("TCK-TEST001");
        ticket.setCustomerName("Synthetic customer");
        ticket.setContent(content);
        ticket.setStatus(status);
        return ticket;
    }
}
