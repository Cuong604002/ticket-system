package com.ticket.system.controller;

import com.ticket.system.dto.ManualClassificationRequest;
import com.ticket.system.dto.TicketResponse;
import com.ticket.system.exception.ManualReviewConflictException;
import com.ticket.system.exception.TicketNotFoundException;
import com.ticket.system.service.TicketHistoryService;
import com.ticket.system.service.TicketRoutingService;
import com.ticket.system.service.TicketService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TicketController.class)
class TicketManualReviewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketService ticketService;

    @MockitoBean
    private TicketHistoryService ticketHistoryService;

    @MockitoBean
    private TicketRoutingService ticketRoutingService;

    @Test
    void manualReviewSuccessReturnsUpdatedTicket() throws Exception {
        when(ticketService.reviewTicket(eq(42L), any(ManualClassificationRequest.class)))
                .thenReturn(new TicketResponse(
                        42L, "TCK-TEST042", "Synthetic customer", "Synthetic content",
                        "REVIEWED", "PAYMENT", 0.37, null, null, null
                ));

        mockMvc.perform(post("/api/tickets/42/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(42))
                .andExpect(jsonPath("$.category").value("PAYMENT"))
                .andExpect(jsonPath("$.status").value("REVIEWED"))
                .andExpect(jsonPath("$.matchScore").value(0.37));

        verify(ticketService).reviewTicket(eq(42L), any(ManualClassificationRequest.class));
    }

    @Test
    void missingTicketReturnsSafeProblemDetail404() throws Exception {
        when(ticketService.reviewTicket(eq(42L), any(ManualClassificationRequest.class)))
                .thenThrow(new TicketNotFoundException(42L));

        mockMvc.perform(post("/api/tickets/42/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.detail").value("Ticket was not found."));
    }

    @Test
    void ticketOutsidePendingReviewReturnsSafeProblemDetail409() throws Exception {
        when(ticketService.reviewTicket(eq(42L), any(ManualClassificationRequest.class)))
                .thenThrow(new ManualReviewConflictException());

        mockMvc.perform(post("/api/tickets/42/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.detail")
                        .value("Ticket must be in PENDING_REVIEW status to be reviewed."));
    }

    @ParameterizedTest(name = "invalid review payload returns 400: {0}")
    @MethodSource("invalidRequests")
    void invalidReviewPayloadReturnsProblemDetail400(String scenario, String request)
            throws Exception {
        mockMvc.perform(post("/api/tickets/42/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(ticketService);
    }

    static Stream<Arguments> invalidRequests() {
        return Stream.of(
                Arguments.of("missing category", "{\"reviewerName\":\"Reviewer\",\"note\":\"Note\"}"),
                Arguments.of("blank category", "{\"category\":\" \",\"reviewerName\":\"Reviewer\",\"note\":\"Note\"}"),
                Arguments.of("unsupported category", "{\"category\":\"DELIVERY\",\"reviewerName\":\"Reviewer\",\"note\":\"Note\"}"),
                Arguments.of("missing reviewerName", "{\"category\":\"PAYMENT\",\"note\":\"Note\"}"),
                Arguments.of("blank reviewerName", "{\"category\":\"PAYMENT\",\"reviewerName\":\" \",\"note\":\"Note\"}"),
                Arguments.of("missing note", "{\"category\":\"PAYMENT\",\"reviewerName\":\"Reviewer\"}"),
                Arguments.of("blank note", "{\"category\":\"PAYMENT\",\"reviewerName\":\"Reviewer\",\"note\":\" \"}")
        );
    }

    private String validRequest() {
        return "{\"category\":\"PAYMENT\",\"reviewerName\":\"Synthetic reviewer\","
                + "\"note\":\"Synthetic test note\"}";
    }
}
