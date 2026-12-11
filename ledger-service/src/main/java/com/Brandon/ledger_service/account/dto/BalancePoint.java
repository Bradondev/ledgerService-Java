package com.Brandon.ledger_service.account.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record BalancePoint(Instant asOf, BigDecimal balance) {
}
