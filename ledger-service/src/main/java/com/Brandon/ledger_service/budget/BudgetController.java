package com.Brandon.ledger_service.budget;

import com.Brandon.ledger_service.budget.dto.BudgetProgress;
import com.Brandon.ledger_service.budget.dto.BudgetRequest;
import com.Brandon.ledger_service.common.TimeRanges;
import com.Brandon.ledger_service.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/budgets")
public class BudgetController {

    private final BudgetService budgetService;

    public BudgetController(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @PostMapping
    public ResponseEntity<BudgetProgress> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody BudgetRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(budgetService.create(CurrentUser.id(jwt), request));
    }

    // Each budget with how much was spent in `month` (YYYY-MM, default current).
    @GetMapping
    public ResponseEntity<List<BudgetProgress>> list(@AuthenticationPrincipal Jwt jwt,
                                                     @RequestParam(required = false) YearMonth month) {
        return ResponseEntity.ok(budgetService.list(CurrentUser.id(jwt), month != null ? month : TimeRanges.currentMonth()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BudgetProgress> get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                              @RequestParam(required = false) YearMonth month) {
        return ResponseEntity.ok(budgetService.get(CurrentUser.id(jwt), id, month != null ? month : TimeRanges.currentMonth()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BudgetProgress> update(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                                 @Valid @RequestBody BudgetRequest request) {
        return ResponseEntity.ok(budgetService.update(CurrentUser.id(jwt), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        budgetService.delete(CurrentUser.id(jwt), id);
        return ResponseEntity.noContent().build();
    }
}
