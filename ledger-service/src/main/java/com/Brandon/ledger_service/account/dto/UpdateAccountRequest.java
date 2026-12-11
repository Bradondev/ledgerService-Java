package com.Brandon.ledger_service.account.dto;

import com.Brandon.ledger_service.account.AccountSubtype;
import jakarta.validation.constraints.Size;

// Body of PATCH /api/accounts/{id}. Null fields are left unchanged.
// Currency and type can't change once money has moved through the account.
public record UpdateAccountRequest(
        @Size(min = 1, max = 255) String name,
        AccountSubtype subtype,
        @Size(max = 255) String institution,
        @Size(max = 10) String mask,
        Boolean archived
) {
}
