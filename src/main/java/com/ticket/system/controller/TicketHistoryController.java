package com.ticket.system.controller;

import com.ticket.system.dto.TicketHistoryResponse;
import com.ticket.system.service.TicketHistoryService;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ticket-history")
public class TicketHistoryController {

    private final TicketHistoryService ticketHistoryService;

    public TicketHistoryController(
            TicketHistoryService ticketHistoryService) {

        this.ticketHistoryService = ticketHistoryService;
    }

    // API lấy toàn bộ lịch sử
    @GetMapping
    public List<TicketHistoryResponse> getAllHistory() {

        return ticketHistoryService.getAllHistory();
    }
}