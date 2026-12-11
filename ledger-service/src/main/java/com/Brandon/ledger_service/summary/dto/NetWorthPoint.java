package com.Brandon.ledger_service.summary.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record NetWorthPoint(Instant asOf, BigDecimal netWorth, BigDecimal assets, BigDecimal liabilities) {
}
