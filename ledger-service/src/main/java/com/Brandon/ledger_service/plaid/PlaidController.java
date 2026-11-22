package com.Brandon.ledger_service.plaid;

import com.Brandon.ledger_service.plaid.dto.ConnectionResponse;
import com.Brandon.ledger_service.plaid.dto.ExchangeTokenRequest;
import com.Brandon.ledger_service.plaid.dto.SandboxConnectRequest;
import com.Brandon.ledger_service.plaid.dto.SyncResult;
import com.Brandon.ledger_service.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

// Linking flow:
//   1. POST /api/plaid/link-token       -> browser opens Plaid Link with it
//   2. user logs in to their bank inside Plaid Link
//   3. POST /api/plaid/exchange          -> we store the access token and sync
// In sandbox, POST /api/plaid/sandbox/connect does 1-3 in one call.
@RestController
@RequestMapping("/api")
public class PlaidController {

    private final PlaidService plaidService;

    public PlaidController(PlaidService plaidService) {
        this.plaidService = plaidService;
    }

    @GetMapping("/plaid/status")
    public ResponseEntity<Map<String, Object>> status() {
        return ResponseEntity.ok(Map.of("configured", plaidService.isConfigured()));
    }

    @PostMapping("/plaid/link-token")
    public ResponseEntity<Map<String, Object>> createLinkToken(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(plaidService.createLinkToken(CurrentUser.id(jwt)));
    }

    @PostMapping("/plaid/exchange")
    public ResponseEntity<SyncResult> exchange(@AuthenticationPrincipal Jwt jwt,
                                               @Valid @RequestBody ExchangeTokenRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(plaidService.exchangePublicToken(CurrentUser.id(jwt), request.publicToken()));
    }

    @PostMapping("/plaid/sandbox/connect")
    public ResponseEntity<SyncResult> sandboxConnect(@AuthenticationPrincipal Jwt jwt,
                                                     @RequestBody(required = false) SandboxConnectRequest request) {
        String institutionId = request == null ? new SandboxConnectRequest(null).institutionIdOrDefault()
                : request.institutionIdOrDefault();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(plaidService.sandboxConnect(CurrentUser.id(jwt), institutionId));
    }

    @GetMapping("/connections")
    public ResponseEntity<List<ConnectionResponse>> listConnections(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(plaidService.listConnections(CurrentUser.id(jwt)));
    }

    @PostMapping("/connections/{id}/sync")
    public ResponseEntity<SyncResult> sync(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok(plaidService.syncConnection(CurrentUser.id(jwt), id));
    }

    @DeleteMapping("/connections/{id}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        plaidService.removeConnection(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
