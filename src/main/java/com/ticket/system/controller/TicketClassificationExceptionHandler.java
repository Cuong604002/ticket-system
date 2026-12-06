package com.ticket.system.controller;

import com.ticket.system.classification.ai.client.AiServiceException;
import com.ticket.system.classification.ai.client.AiServiceHttpException;
import com.ticket.system.classification.ai.client.AiServiceInvalidResponseException;
import com.ticket.system.classification.ai.client.AiServiceQuotaException;
import com.ticket.system.classification.ai.client.AiServiceTimeoutException;
import com.ticket.system.classification.ai.client.AiServiceUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class TicketClassificationExceptionHandler {

    @ExceptionHandler(AiServiceException.class)
    public ResponseEntity<ProblemDetail> handleAiServiceException(
            AiServiceException exception) {

        HttpStatus status;
        String detail;

        if (exception instanceof AiServiceUnavailableException) {
            status = HttpStatus.SERVICE_UNAVAILABLE;
            detail = "AI classification service is unavailable.";
        } else if (exception instanceof AiServiceTimeoutException) {
            status = HttpStatus.GATEWAY_TIMEOUT;
            detail = "AI classification service timed out.";
        } else if (exception instanceof AiServiceQuotaException) {
            status = HttpStatus.TOO_MANY_REQUESTS;
            detail = "AI classification service rate limit was reached.";
        } else if (exception instanceof AiServiceInvalidResponseException
                || exception instanceof AiServiceHttpException) {
            status = HttpStatus.BAD_GATEWAY;
            detail = "AI classification service returned an invalid or unexpected response.";
        } else {
            status = HttpStatus.BAD_GATEWAY;
            detail = "AI classification service request failed.";
        }

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        return ResponseEntity.status(status).body(problem);
    }
}
