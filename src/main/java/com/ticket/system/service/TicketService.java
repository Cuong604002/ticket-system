package com.ticket.system.service;

import com.ticket.system.dto.CreateTicketRequest;
import com.ticket.system.dto.ManualClassificationRequest;
import com.ticket.system.dto.TicketResponse;
import com.ticket.system.dto.UpdateTicketStatusRequest;
import com.ticket.system.entity.Ticket;
import com.ticket.system.entity.TicketHistory;
import com.ticket.system.entity.TicketStatusHistory;
import com.ticket.system.exception.ManualReviewConflictException;
import com.ticket.system.exception.TicketNotFoundException;
import com.ticket.system.repository.TicketRepository;
import com.ticket.system.repository.TicketHistoryRepository;
import com.ticket.system.repository.TicketStatusHistoryRepository;
import com.ticket.system.service.classification.TicketClassificationCoordinator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class TicketService {

    private final TicketRepository ticketRepository;
    private final TicketHistoryRepository historyRepository;
    private final TicketStatusHistoryRepository statusHistoryRepository;
    private final TicketClassificationCoordinator classificationCoordinator;

    public TicketService(
            TicketRepository ticketRepository,
            TicketHistoryRepository historyRepository,
            TicketStatusHistoryRepository statusHistoryRepository,
            TicketClassificationCoordinator classificationCoordinator) {

        this.ticketRepository = ticketRepository;
        this.historyRepository = historyRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.classificationCoordinator = classificationCoordinator;
    }

    // 1. Tạo Ticket
    public TicketResponse createTicket(CreateTicketRequest request) {

        Ticket ticket = new Ticket();

        ticket.setTicketCode(
                "TCK-" + UUID.randomUUID()
                        .toString()
                        .substring(0, 8)
                        .toUpperCase()
        );

        ticket.setCustomerName(request.getCustomerName());
        ticket.setContent(request.getContent());
        ticket.setStatus("NEW");
        ticket.setCreatedAt(LocalDateTime.now());

        ticket.setCategory(null);
        ticket.setMatchScore(null);

        Ticket savedTicket = ticketRepository.save(ticket);

        return convertToResponse(savedTicket);
    }

    // 2. Lấy danh sách Ticket
    public List<TicketResponse> getAllTickets() {

        return ticketRepository.findAll()
                .stream()
                .map(this::convertToResponse)
                .toList();
    }

    // 3. Lấy chi tiết Ticket
    public TicketResponse getTicketById(Long id) {

        Ticket ticket = findTicket(id);

        return convertToResponse(ticket);
    }

    // 4. Phân loại Ticket
    public TicketResponse classifyTicket(Long id) {
        return classificationCoordinator.classify(id);
    }

    // 5. Lấy danh sách Ticket chờ kiểm tra
    public List<TicketResponse> getPendingReviewTickets() {

        return ticketRepository.findByStatus("PENDING_REVIEW")
                .stream()
                .map(this::convertToResponse)
                .toList();
    }

    // 6. Nhân viên phân loại thủ công
    @Transactional
    public TicketResponse reviewTicket(
            Long id,
            ManualClassificationRequest request) {

        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new TicketNotFoundException(id));

        if (!"PENDING_REVIEW".equals(ticket.getStatus())) {
            throw new ManualReviewConflictException();
        }

        String oldCategory = ticket.getCategory();

        // Cập nhật kết quả nhân viên xác nhận
        ticket.setCategory(request.getCategory());
        ticket.setStatus("REVIEWED");

        // Ghi nhận lịch sử xử lý
        TicketHistory history = new TicketHistory();

        history.setTicket(ticket);
        history.setOldCategory(oldCategory);
        history.setNewCategory(request.getCategory());
        history.setChangedBy(request.getReviewerName());
        history.setChangedAt(LocalDateTime.now());
        history.setNote(request.getNote());

        historyRepository.save(history);

        Ticket updatedTicket = ticketRepository.save(ticket);

        return convertToResponse(updatedTicket);
    }

    // Cập nhật trạng thái theo vòng đời ROUTED -> IN_PROGRESS -> COMPLETED
    @Transactional
    public TicketResponse updateStatus(
            Long id,
            UpdateTicketStatusRequest request) {

        Ticket ticket = ticketRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Không tìm thấy Ticket có ID: " + id
                ));

        String oldStatus = ticket.getStatus();
        String newStatus = request.getStatus();

        boolean validTransition =
                ("ROUTED".equals(oldStatus)
                        && "IN_PROGRESS".equals(newStatus))
                || ("IN_PROGRESS".equals(oldStatus)
                        && "COMPLETED".equals(newStatus));

        if (!validTransition) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Không thể chuyển trạng thái từ " + oldStatus
                            + " sang " + newStatus
            );
        }

        ticket.setStatus(newStatus);
        Ticket updatedTicket = ticketRepository.save(ticket);

        TicketStatusHistory history = new TicketStatusHistory();
        history.setTicket(updatedTicket);
        history.setOldStatus(oldStatus);
        history.setNewStatus(newStatus);
        history.setChangedBy(request.getChangedBy().trim());
        history.setChangedAt(LocalDateTime.now());
        history.setNote(request.getNote().trim());
        statusHistoryRepository.save(history);

        return convertToResponse(updatedTicket);
    }

    // Tìm Ticket theo ID
    private Ticket findTicket(Long id) {

        return ticketRepository.findById(id)
                .orElseThrow(() -> new RuntimeException(
                        "Không tìm thấy Ticket có ID: " + id
                ));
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
