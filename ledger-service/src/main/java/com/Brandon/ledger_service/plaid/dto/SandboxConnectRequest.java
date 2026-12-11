package com.Brandon.ledger_service.plaid.dto;

// Optional body for POST /api/plaid/sandbox/connect.
// ins_109508 is Plaid's "First Platypus Bank" test institution.
public record SandboxConnectRequest(String institutionId) {

    public String institutionIdOrDefault() {
        return institutionId == null || institutionId.isBlank() ? "ins_109508" : institutionId;
    }
}
