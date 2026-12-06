
package com.ticket.system.controller;

import com.ticket.system.dto.CreateTicketRequest;
import com.ticket.system.dto.ManualClassificationRequest;
import com.ticket.system.dto.TicketResponse;
import com.ticket.system.dto.TicketHistoryResponse;
import com.ticket.system.dto.UpdateTicketStatusRequest;

import com.ticket.system.service.TicketService;
import com.ticket.system.service.TicketHistoryService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.ticket.system.service.TicketRoutingService;
import java.util.List;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final TicketHistoryService ticketHistoryService;
    private final TicketRoutingService ticketRoutingService;

    public TicketController(
            TicketService ticketService,
            TicketHistoryService ticketHistoryService,
            TicketRoutingService ticketRoutingService) {

        this.ticketService = ticketService;
        this.ticketHistoryService = ticketHistoryService;
        this.ticketRoutingService = ticketRoutingService;
    }

    // Giai đoạn 1: Tạo Ticket
    @PostMapping
    public ResponseEntity<TicketResponse> createTicket(
            @Valid @RequestBody CreateTicketRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ticketService.createTicket(request));
    }

    // Giai đoạn 2: Lấy danh sách Ticket
    @GetMapping
    public ResponseEntity<List<TicketResponse>> getAllTickets() {

        return ResponseEntity.ok(ticketService.getAllTickets());
    }

    // Giai đoạn 3: Lấy chi tiết Ticket
    @GetMapping("/{id}")
    public ResponseEntity<TicketResponse> getTicketById(
            @PathVariable Long id) {

        return ResponseEntity.ok(ticketService.getTicketById(id));
    }

    // Giai đoạn 4 và 5: Phân loại Ticket
    @PostMapping("/{id}/classify")
    public ResponseEntity<TicketResponse> classifyTicket(
            @PathVariable Long id) {

        return ResponseEntity.ok(ticketService.classifyTicket(id));
    }

    // Giai đoạn 6: Danh sách Ticket chờ kiểm tra
    @GetMapping("/pending-review")
    public ResponseEntity<List<TicketResponse>> getPendingReviewTickets() {

        return ResponseEntity.ok(
                ticketService.getPendingReviewTickets()
        );
    }

    // Giai đoạn 6: Nhân viên xác nhận Category thủ công
    @PostMapping("/{id}/review")
    public ResponseEntity<TicketResponse> reviewTicket(
            @PathVariable Long id,
            @Valid @RequestBody ManualClassificationRequest request) {

        return ResponseEntity.ok(
                ticketService.reviewTicket(id, request)
        );
    }

    // Giai đoạn 7: Xem lịch sử của một Ticket
    @GetMapping("/{id}/history")
    public ResponseEntity<List<TicketHistoryResponse>> getTicketHistory(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                ticketHistoryService.getHistoryByTicketId(id)
        );
    }
    // Giai đoạn 8: Tự động chuyển Ticket
    @PostMapping("/{id}/route")
    public ResponseEntity<TicketResponse> routeTicket(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                ticketRoutingService.routeTicket(id)
        );
    }

    // Giai đoạn 9.7: Cập nhật trạng thái theo vòng đời Ticket
    @PatchMapping("/{id}/status")
    public ResponseEntity<TicketResponse> updateTicketStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateTicketStatusRequest request) {

        return ResponseEntity.ok(ticketService.updateStatus(id, request));
    }
}
