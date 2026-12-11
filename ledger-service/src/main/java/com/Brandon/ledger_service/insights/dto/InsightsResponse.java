package com.Brandon.ledger_service.insights.dto;

import java.time.Instant;
import java.util.List;

// configured = whether the server has a Claude API key; the rest is null until
// insights have been generated for this user.
public record InsightsResponse(
        boolean configured,
        String model,
        String month,
        String headline,
        List<String> insights,
        Instant generatedAt
) {
    public static InsightsResponse empty(boolean configured, String model) {
        return new InsightsResponse(configured, model, null, null, List.of(), null);
    }
}
