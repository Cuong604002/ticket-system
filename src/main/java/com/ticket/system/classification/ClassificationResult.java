package com.ticket.system.classification;

public record ClassificationResult(
        String category,
        double matchScore
) {
}