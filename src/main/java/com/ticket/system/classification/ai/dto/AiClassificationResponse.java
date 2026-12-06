package com.ticket.system.classification.ai.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AiClassificationResponse(
        @JsonProperty("requestId") String requestId,
        @JsonProperty("category") String category,
        @JsonProperty("confidenceScore") Double confidenceScore,
        @JsonProperty("modelVersion") String modelVersion,
        @JsonProperty("abstained") Boolean abstained,
        @JsonProperty("reason") String reason
) {
}
