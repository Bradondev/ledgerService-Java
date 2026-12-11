package com.Brandon.ledger_service.insights;

import com.Brandon.ledger_service.insights.dto.InsightsResponse;
import com.Brandon.ledger_service.security.CurrentUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping("/api/insights")
public class InsightsController {

    private final InsightsService insightsService;

    public InsightsController(InsightsService insightsService) {
        this.insightsService = insightsService;
    }

    // The last insights generated for this user; never calls Claude.
    @GetMapping
    public ResponseEntity<InsightsResponse> latest(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(insightsService.latest(CurrentUser.id(jwt)));
    }

    // Asks Claude for fresh insights from the user's current numbers.
    @PostMapping
    public ResponseEntity<InsightsResponse> generate(@AuthenticationPrincipal Jwt jwt,
                                                     @RequestParam(defaultValue = "USD") String currency) {
        return ResponseEntity.ok(insightsService.generate(CurrentUser.id(jwt), currency.toUpperCase(Locale.ROOT)));
    }
}
