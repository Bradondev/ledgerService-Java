package com.Brandon.ledger_service.transaction;

import com.Brandon.ledger_service.account.Account;
import com.Brandon.ledger_service.account.AccountService;
import com.Brandon.ledger_service.common.PageResponse;
import com.Brandon.ledger_service.security.CurrentUser;
import com.Brandon.ledger_service.transaction.dto.RecordTransactionRequest;
import com.Brandon.ledger_service.transaction.dto.TransactionResponse;
import com.Brandon.ledger_service.transaction.dto.TransferRequest;
import com.Brandon.ledger_service.transaction.dto.UpdateTransactionRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/transactions")
public class TransactionController {

    private final TransactionService transactionService;
    private final AccountService accountService;

    public TransactionController(TransactionService transactionService, AccountService accountService) {
        this.transactionService = transactionService;
        this.accountService = accountService;
    }

    // Create: income or expense on one account.
    @PostMapping
    public ResponseEntity<TransactionResponse> record(@AuthenticationPrincipal Jwt jwt,
                                                      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                                      @Valid @RequestBody RecordTransactionRequest request) {
        TransactionResponse response = transactionService.record(CurrentUser.id(jwt), request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Create: move money between two of your accounts.
    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(@AuthenticationPrincipal Jwt jwt,
                                                        @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                                        @Valid @RequestBody TransferRequest request) {
        TransactionResponse response = transactionService.transfer(CurrentUser.id(jwt), request, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    // Read: newest first, filterable and paged.
    @GetMapping
    public ResponseEntity<PageResponse<TransactionResponse>> list(@AuthenticationPrincipal Jwt jwt,
                                                                  @RequestParam(required = false) UUID accountId,
                                                                  @RequestParam(required = false) TransactionType type,
                                                                  @RequestParam(required = false) String category,
                                                                  @RequestParam(required = false) Instant from,
                                                                  @RequestParam(required = false) Instant to,
                                                                  @RequestParam(required = false) String q,
                                                                  @RequestParam(defaultValue = "0") int page,
                                                                  @RequestParam(defaultValue = "50") int size) {
        TransactionService.TransactionQuery query = new TransactionService.TransactionQuery(accountId, type, category, from, to, q);
        return ResponseEntity.ok(transactionService.list(CurrentUser.id(jwt), query, page, size));
    }

    @GetMapping("/categories")
    public ResponseEntity<List<String>> categories() {
        return ResponseEntity.ok(Categories.ALL);
    }

    @GetMapping(value = "/export", produces = "text/csv")
    public ResponseEntity<String> exportCsv(@AuthenticationPrincipal Jwt jwt,
                                            @RequestParam(required = false) UUID accountId,
                                            @RequestParam(required = false) Instant from,
                                            @RequestParam(required = false) Instant to) {
        UUID ownerId = CurrentUser.id(jwt);
        Map<UUID, String> accountNames = accountService.visibleAccounts(ownerId, true).stream()
                .collect(Collectors.toMap(Account::getId, Account::getName));
        Function<UUID, String> name = id -> id == null ? "" : accountNames.getOrDefault(id, "");

        StringBuilder csv = new StringBuilder("date,type,status,amount,currency,from_account,to_account,category,merchant,description\n");
        for (Transaction t : transactionService.listForExport(ownerId,
                new TransactionService.TransactionQuery(accountId, null, null, from, to, null))) {
            csv.append(t.getOccurredAt()).append(',')
                    .append(t.getType()).append(',')
                    .append(t.getStatus()).append(',')
                    .append(t.getAmount().setScale(2, RoundingMode.HALF_UP)).append(',')
                    .append(t.getCurrency()).append(',')
                    .append(csvCell(name.apply(t.getFromAccountId()))).append(',')
                    .append(csvCell(name.apply(t.getToAccountId()))).append(',')
                    .append(csvCell(t.getCategory())).append(',')
                    .append(csvCell(t.getMerchantName())).append(',')
                    .append(csvCell(t.getDescription())).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"transactions.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv.toString());
    }

    @GetMapping("/{id}")
    public ResponseEntity<TransactionResponse> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(transactionService.get(CurrentUser.id(jwt), id));
    }

    // Update: description / category / merchant only.
    @PatchMapping("/{id}")
    public ResponseEntity<TransactionResponse> update(@AuthenticationPrincipal Jwt jwt,
                                                      @PathVariable UUID id,
                                                      @Valid @RequestBody UpdateTransactionRequest request) {
        return ResponseEntity.ok(transactionService.update(CurrentUser.id(jwt), id, request));
    }

    // Delete: reverses the transaction (see TransactionService.delete).
    @DeleteMapping("/{id}")
    public ResponseEntity<TransactionResponse> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(transactionService.delete(CurrentUser.id(jwt), id));
    }

    // Quotes a CSV cell when needed, and neutralizes leading = + - @ so the
    // file can't run formulas when opened in a spreadsheet.
    static String csvCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String v = "=+-@".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
