package com.Brandon.ledger_service.summary;

import com.Brandon.ledger_service.security.CurrentUser;
import com.Brandon.ledger_service.summary.dto.NetWorthPoint;
import com.Brandon.ledger_service.summary.dto.SummaryResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/summary")
public class SummaryController {

    private final SummaryService summaryService;

    public SummaryController(SummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @GetMapping
    public ResponseEntity<SummaryResponse> summary(@AuthenticationPrincipal Jwt jwt,
                                                   @RequestParam(defaultValue = "USD") String currency,
                                                   @RequestParam(defaultValue = "6") int months) {
        return ResponseEntity.ok(summaryService.summarize(CurrentUser.id(jwt), currency, months));
    }

    @GetMapping("/net-worth-history")
    public ResponseEntity<List<NetWorthPoint>> netWorthHistory(@AuthenticationPrincipal Jwt jwt,
                                                               @RequestParam(defaultValue = "USD") String currency,
                                                               @RequestParam(defaultValue = "12") int months) {
        return ResponseEntity.ok(summaryService.netWorthHistory(CurrentUser.id(jwt), currency, months));
    }
}
