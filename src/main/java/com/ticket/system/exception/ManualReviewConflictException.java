package com.ticket.system.exception;

public class ManualReviewConflictException extends RuntimeException {

    public ManualReviewConflictException() {
        super("Ticket is not awaiting manual review.");
    }
}
