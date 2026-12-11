package com.Brandon.ledger_service.insights;

import com.Brandon.ledger_service.account.AccountSubtype;
import com.Brandon.ledger_service.account.AccountType;
import com.Brandon.ledger_service.budget.BudgetService;
import com.Brandon.ledger_service.budget.dto.BudgetProgress;
import com.Brandon.ledger_service.exception.ExternalServiceException;
import com.Brandon.ledger_service.insights.dto.InsightsResponse;
import com.Brandon.ledger_service.summary.SummaryService;
import com.Brandon.ledger_service.summary.dto.SummaryResponse;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static java.math.BigDecimal.valueOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Runs InsightsService against a local stand-in for the Messages API, so the
// request shape and reply parsing are checked without a real key or any cost.
class InsightsServiceTest {

    private static final UUID OWNER = UUID.randomUUID();

    private final SummaryService summaryService = mock(SummaryService.class);
    private final BudgetService budgetService = mock(BudgetService.class);
    private final List<String> requestBodies = new CopyOnWriteArrayList<>();
    private final AtomicReference<String> betaHeader = new AtomicReference<>();
    private final AtomicReference<String> apiKeyHeader = new AtomicReference<>();
    private final AtomicReference<String> reply = new AtomicReference<>();
    private HttpServer server;

    @BeforeEach
    void startMockApi() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/messages", exchange -> {
            requestBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            betaHeader.set(exchange.getRequestHeaders().getFirst("anthropic-beta"));
            apiKeyHeader.set(exchange.getRequestHeaders().getFirst("x-api-key"));
            byte[] body = reply.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        when(summaryService.summarize(any(), anyString(), anyInt())).thenReturn(sampleSummary());
        when(budgetService.list(any(), any())).thenReturn(List.of(new BudgetProgress(UUID.randomUUID(),
                "ENTERTAINMENT", valueOf(40), "USD", "2026-12", valueOf(81), valueOf(-41), 203, "OVER")));
    }

    @AfterEach
    void stopMockApi() {
        server.stop(0);
    }

    private InsightsService service(String apiKey) {
        return new InsightsService(summaryService, budgetService, apiKey, "claude-opus-5-5",
                "http://127.0.0.1:" + server.getAddress().getPort());
    }

    private static String message(String stopReason, String text) {
        String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"");
        return """
                {"id":"msg_test","type":"message","role":"assistant","model":"claude-opus-5-5",
                 "content":[{"type":"text","text":"%s"}],
                 "stop_reason":"%s","stop_sequence":null,
                 "usage":{"input_tokens":120,"output_tokens":80}}""".formatted(escaped, stopReason);
    }

    @Test
    void generatesInsightsFromAggregatesOnly() {
        reply.set(message("end_turn",
                "{\"headline\":\"You saved most of this month's income.\",\"insights\":[\"Entertainment is at 203% of its $40 budget.\",\"Rent is your largest category.\"]}"));

        InsightsResponse result = service("test-key").generate(OWNER, "USD");

        assertThat(result.headline()).isEqualTo("You saved most of this month's income.");
        assertThat(result.insights()).hasSize(2).first().asString().contains("203%");
        assertThat(result.model()).isEqualTo("claude-opus-5-5");
        assertThat(apiKeyHeader.get()).isEqualTo("test-key");
        assertThat(betaHeader.get()).contains("server-side-fallback-2026-07-01");

        String body = requestBodies.getFirst();
        assertThat(body).contains("\"model\":\"claude-opus-5-5\"", "\"fallbacks\":\"default\"", "\"effort\":\"low\"",
                "json_schema", "Entertainment".toLowerCase(), "203%");
        // Only totals go to Claude: no account names, institutions or card digits.
        assertThat(body).doesNotContain("Everyday Checking", "Chase", "4321");
    }

    @Test
    void secondClickWithinCooldownReusesTheLastResult() {
        reply.set(message("end_turn", "{\"headline\":\"h\",\"insights\":[\"i\"]}"));
        InsightsService service = service("test-key");

        InsightsResponse first = service.generate(OWNER, "USD");
        InsightsResponse second = service.generate(OWNER, "USD");

        assertThat(second).isSameAs(first);
        assertThat(requestBodies).hasSize(1);
        assertThat(service.latest(OWNER)).isSameAs(first);
    }

    @Test
    void refusalBecomesBadGateway() {
        reply.set(message("refusal", ""));

        assertThatThrownBy(() -> service("test-key").generate(OWNER, "USD"))
                .isInstanceOfSatisfying(ExternalServiceException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void withoutAKeyTheFeatureIsOff() {
        InsightsService service = service("");

        assertThat(service.isConfigured()).isFalse();
        assertThat(service.latest(OWNER).configured()).isFalse();
        assertThatThrownBy(() -> service.generate(OWNER, "USD"))
                .isInstanceOfSatisfying(ExternalServiceException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(requestBodies).isEmpty();
    }

    private static SummaryResponse sampleSummary() {
        return new SummaryResponse("USD", valueOf(61106), valueOf(64103), valueOf(2997),
                List.of(new SummaryResponse.AccountSlice(UUID.randomUUID(), "Everyday Checking", AccountType.ASSET,
                                AccountSubtype.CHECKING, "Chase", "USD", valueOf(36303), valueOf(36303)),
                        new SummaryResponse.AccountSlice(UUID.randomUUID(), "Sapphire Card 4321", AccountType.LIABILITY,
                                AccountSubtype.CREDIT_CARD, "Chase", "USD", valueOf(-2997), valueOf(-2997))),
                List.of(new SummaryResponse.InstitutionTotal("Chase", valueOf(33306), 2)),
                "2026-12", valueOf(3033), valueOf(189),
                List.of(new SummaryResponse.CategoryTotal("ENTERTAINMENT", valueOf(81)),
                        new SummaryResponse.CategoryTotal("RENT_AND_UTILITIES", valueOf(108))),
                List.of(new SummaryResponse.MonthCashflow("2026-11", valueOf(6231), valueOf(925), valueOf(5306)),
                        new SummaryResponse.MonthCashflow("2026-12", valueOf(3033), valueOf(189), valueOf(2844))),
                null, List.of(), Instant.now());
    }
}
