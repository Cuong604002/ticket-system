
package com.ticket.system.service;

import com.ticket.system.dto.TicketResponse;
import com.ticket.system.entity.Ticket;
import com.ticket.system.repository.TicketRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

@Service
public class TicketRoutingService {

    private final TicketRepository ticketRepository;

    public TicketRoutingService(
            TicketRepository ticketRepository) {

        this.ticketRepository = ticketRepository;
    }

    // Giai đoạn 8: Tự động chuyển Ticket đến phòng ban
    @Transactional
    public TicketResponse routeTicket(Long id) {

        // 1. Tìm Ticket
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy Ticket có ID: " + id
                ));

        // 2. Kiểm tra Ticket đã được chuyển chưa
        if ("ROUTED".equals(ticket.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ticket đã được chuyển đến phòng ban"
            );
        }

        // 3. Kiểm tra trạng thái Ticket
        if (!"CLASSIFIED".equals(ticket.getStatus())
                && !"REVIEWED".equals(ticket.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ticket chưa đủ điều kiện để chuyển phòng ban"
            );
        }

        // 4. Xác định phòng ban theo Category
        String department;

        switch (ticket.getCategory()) {

            case "PAYMENT":
                department = "PAYMENT_DEPARTMENT";
                break;

            case "ACCOUNT":
                department = "ACCOUNT_DEPARTMENT";
                break;

            case "TECHNICAL":
                department = "TECHNICAL_DEPARTMENT";
                break;

            default:
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Category không hợp lệ để chuyển phòng ban"
                );
        }

        // 5. Cập nhật thông tin chuyển phòng ban
        ticket.setAssignedDepartment(department);
        ticket.setRoutedAt(LocalDateTime.now());
        ticket.setStatus("ROUTED");

        // 6. Lưu Ticket vào database
        Ticket savedTicket = ticketRepository.save(ticket);

        // 7. Chuyển Entity thành Response
        return convertToResponse(savedTicket);
    }

    // Chuyển Entity thành DTO
    private TicketResponse convertToResponse(Ticket ticket) {

        return new TicketResponse(
                ticket.getId(),
                ticket.getTicketCode(),
                ticket.getCustomerName(),
                ticket.getContent(),
                ticket.getStatus(),
                ticket.getCategory(),
                ticket.getMatchScore(),
                ticket.getCreatedAt(),
                ticket.getAssignedDepartment(),
                ticket.getRoutedAt()
        );
    }
}
