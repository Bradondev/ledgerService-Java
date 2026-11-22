package com.Brandon.ledger_service.plaid.dto;

import jakarta.validation.constraints.NotBlank;

// The public_token Plaid Link hands the browser after the user logs in to their bank.
public record ExchangeTokenRequest(@NotBlank(message = "publicToken is required") String publicToken) {
}
