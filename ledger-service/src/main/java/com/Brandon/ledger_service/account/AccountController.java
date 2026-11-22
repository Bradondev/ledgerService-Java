package com.Brandon.ledger_service.account;

import com.Brandon.ledger_service.account.dto.AccountResponse;
import com.Brandon.ledger_service.account.dto.BalancePoint;
import com.Brandon.ledger_service.account.dto.BalanceResponse;
import com.Brandon.ledger_service.account.dto.CreateAccountRequest;
import com.Brandon.ledger_service.account.dto.UpdateAccountRequest;
import com.Brandon.ledger_service.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// Full CRUD for the user's accounts. Every handler scopes by the caller's id
// from the JWT; ids belonging to other users return 404.
@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(@AuthenticationPrincipal Jwt jwt,
                                                         @Valid @RequestBody CreateAccountRequest request) {
        AccountResponse response = accountService.createAccount(CurrentUser.id(jwt), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<AccountResponse>> listAccounts(@AuthenticationPrincipal Jwt jwt,
                                                              @RequestParam(defaultValue = "false") boolean includeArchived) {
        return ResponseEntity.ok(accountService.listAccounts(CurrentUser.id(jwt), includeArchived));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AccountResponse> getAccount(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(accountService.getAccount(CurrentUser.id(jwt), id));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<AccountResponse> updateAccount(@AuthenticationPrincipal Jwt jwt,
                                                         @PathVariable UUID id,
                                                         @Valid @RequestBody UpdateAccountRequest request) {
        return ResponseEntity.ok(accountService.updateAccount(CurrentUser.id(jwt), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> deleteAccount(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        AccountService.DeleteOutcome outcome = accountService.deleteAccount(CurrentUser.id(jwt), id);
        return ResponseEntity.ok(Map.of("id", id, "outcome", outcome));
    }

    @GetMapping("/{id}/balance")
    public ResponseEntity<BalanceResponse> getBalance(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID id,
            @RequestParam(required = false) Instant asOf) {
        return ResponseEntity.ok(accountService.getBalance(CurrentUser.id(jwt), id, asOf));
    }

    @GetMapping("/{id}/history")
    public ResponseEntity<List<BalancePoint>> getHistory(@AuthenticationPrincipal Jwt jwt,
                                                         @PathVariable UUID id,
                                                         @RequestParam(defaultValue = "6") int months) {
        return ResponseEntity.ok(accountService.getHistory(CurrentUser.id(jwt), id, months));
    }
}
