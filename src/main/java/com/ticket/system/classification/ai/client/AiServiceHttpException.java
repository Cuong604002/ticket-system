package com.ticket.system.classification.ai.client;

public class AiServiceHttpException extends AiServiceException {

    private final int statusCode;

    public AiServiceHttpException(int statusCode) {
        super("AI Service returned an unexpected HTTP status: " + statusCode + ".");
        this.statusCode = statusCode;
    }

    public AiServiceHttpException(int statusCode, Throwable cause) {
        super("AI Service returned an unexpected HTTP status: " + statusCode + ".", cause);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
