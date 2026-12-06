package com.ticket.system.service;

import com.ticket.system.entity.Ticket;
import com.ticket.system.repository.TicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class TicketRoutingServiceTest {

    private TicketRepository ticketRepository;
    private TicketRoutingService routingService;

    @BeforeEach
    void setUp() {
        ticketRepository = mock(TicketRepository.class);
        routingService = new TicketRoutingService(ticketRepository);
    }

    @ParameterizedTest
    @MethodSource("categoryDepartments")
    void autoRoutingStillMapsClassifiedTicketToExpectedDepartment(
            String category, String department) {
        Ticket ticket = new Ticket();
        ticket.setId(7L);
        ticket.setTicketCode("TCK-TEST007");
        ticket.setCustomerName("Synthetic customer");
        ticket.setContent("Synthetic content");
        ticket.setCategory(category);
        ticket.setStatus("CLASSIFIED");
        when(ticketRepository.findById(7L)).thenReturn(Optional.of(ticket));
        when(ticketRepository.save(ticket)).thenReturn(ticket);

        var response = routingService.routeTicket(7L);

        assertEquals(department, response.getAssignedDepartment());
        assertEquals("ROUTED", response.getStatus());
        verify(ticketRepository).save(ticket);
    }

    static Stream<Arguments> categoryDepartments() {
        return Stream.of(
                Arguments.of("PAYMENT", "PAYMENT_DEPARTMENT"),
                Arguments.of("ACCOUNT", "ACCOUNT_DEPARTMENT"),
                Arguments.of("TECHNICAL", "TECHNICAL_DEPARTMENT")
        );
    }
}
