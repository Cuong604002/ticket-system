package com.ticket.system.controller;

import com.ticket.system.exception.ManualReviewConflictException;
import com.ticket.system.exception.TicketNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class TicketManualReviewExceptionHandler {

    @ExceptionHandler(TicketNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleTicketNotFound(
            TicketNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "Ticket was not found.");
    }

    @ExceptionHandler(ManualReviewConflictException.class)
    public ResponseEntity<ProblemDetail> handleManualReviewConflict(
            ManualReviewConflictException exception) {
        return problem(
                HttpStatus.CONFLICT,
                "Ticket must be in PENDING_REVIEW status to be reviewed."
        );
    }

    private ResponseEntity<ProblemDetail> problem(
            HttpStatus status,
            String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        return ResponseEntity.status(status).body(problem);
    }
}
