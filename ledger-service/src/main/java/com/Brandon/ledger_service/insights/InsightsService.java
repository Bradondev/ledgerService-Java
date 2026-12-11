package com.Brandon.ledger_service.insights;

import com.Brandon.ledger_service.budget.BudgetService;
import com.Brandon.ledger_service.budget.dto.BudgetProgress;
import com.Brandon.ledger_service.exception.ExternalServiceException;
import com.Brandon.ledger_service.insights.dto.InsightsResponse;
import com.Brandon.ledger_service.summary.SummaryService;
import com.Brandon.ledger_service.summary.dto.SummaryResponse;
import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.errors.AnthropicException;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.beta.messages.BetaOutputConfig;
import com.anthropic.models.beta.messages.BetaStopReason;
import com.anthropic.models.beta.messages.MessageCreateParams;
import com.anthropic.models.beta.messages.StructuredMessageCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

// Third external API: Claude (Anthropic). Turns the user's dashboard numbers into
// a few plain-language observations and suggestions. Private API: needs
// ANTHROPIC_API_KEY. Only aggregates are sent (totals, categories, budgets) -
// never account names, institutions, card numbers or individual transactions.
@Service
public class InsightsService {

    private static final Logger log = LoggerFactory.getLogger(InsightsService.class);

    // A click within this window returns the previous result instead of paying for a new one.
    private static final Duration COOLDOWN = Duration.ofSeconds(30);

    // Server-side refusal fallback: if a safety classifier declines, the API retries on
    // another model instead of returning nothing.
    private static final String FALLBACK_BETA = "server-side-fallback-2026-07-01";

    private static final String SYSTEM_PROMPT = """
            You are the insights assistant in Ledger, a personal finance app that combines a
            person's bank accounts into one view. You receive their numbers for the current
            month and the last six months, already converted into one currency.

            Write a one-sentence headline and three to five insights. Each insight is one or two
            short sentences that point at something specific in the numbers (a category, a
            budget, a month-to-month change) and, where useful, a concrete next step. Quote the
            figures you rely on. Use only the numbers provided; if the data is too thin to say
            much (for example no spending yet this month), say so plainly instead of guessing.

            Speak to the person directly ("you"). Keep it practical and neutral: no investment,
            tax or legal advice, no judgement, no markdown.""";

    // Claude's reply, parsed straight into this record by the SDK's structured outputs.
    public record InsightsOutput(String headline, List<String> insights) {
    }

    private final SummaryService summaryService;
    private final BudgetService budgetService;
    private final String model;
    private final AnthropicClient client;
    private final Map<UUID, InsightsResponse> latestByOwner = new ConcurrentHashMap<>();

    public InsightsService(SummaryService summaryService,
                           BudgetService budgetService,
                           @Value("${app.ai.anthropic-api-key}") String apiKey,
                           @Value("${app.ai.model}") String model,
                           @Value("${app.ai.base-url}") String baseUrl) {
        this.summaryService = summaryService;
        this.budgetService = budgetService;
        this.model = model;
        if (apiKey.isBlank()) {
            this.client = null;
        } else {
            // The SDK default (10 min, 2 retries) would outlast nginx's 120 s proxy timeout
            // and leave the button spinning; 60 s with one retry fits inside it.
            var builder = AnthropicOkHttpClient.builder().apiKey(apiKey)
                    .timeout(Duration.ofSeconds(60))
                    .maxRetries(1);
            // Only for tests / local mocks; normally the SDK's default endpoint.
            if (!baseUrl.isBlank()) {
                builder.baseUrl(baseUrl);
            }
            this.client = builder.build();
        }
    }

    public boolean isConfigured() {
        return client != null;
    }

    // The last generated insights, without calling Claude (dashboard load is free).
    public InsightsResponse latest(UUID ownerId) {
        InsightsResponse latest = latestByOwner.get(ownerId);
        return latest != null ? latest : InsightsResponse.empty(isConfigured(), model);
    }

    public InsightsResponse generate(UUID ownerId, String baseCurrency) {
        if (client == null) {
            throw new ExternalServiceException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI insights are off: the server has no ANTHROPIC_API_KEY");
        }
        InsightsResponse previous = latestByOwner.get(ownerId);
        if (previous != null && previous.generatedAt().plus(COOLDOWN).isAfter(Instant.now())) {
            return previous;
        }

        SummaryResponse summary = summaryService.summarize(ownerId, baseCurrency, 6);
        List<BudgetProgress> budgets = budgetService.list(ownerId, YearMonth.now());

        StructuredMessageCreateParams<InsightsOutput> params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(16000L)
                .system(SYSTEM_PROMPT)
                .addUserMessage(describe(summary, budgets))
                .addBeta(FALLBACK_BETA)
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                // A short summary doesn't need deep reasoning; low effort keeps it quick.
                .outputConfig(InsightsOutput.class, BetaOutputConfig.Effort.LOW)
                .build();

        InsightsOutput output;
        try {
            var message = client.beta().messages().create(params);
            BetaStopReason stop = message.stopReason().orElse(null);
            if (BetaStopReason.REFUSAL.equals(stop)) {
                throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "Claude declined to generate insights");
            }
            if (BetaStopReason.MAX_TOKENS.equals(stop)) {
                throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "Claude's answer was cut off; try again");
            }
            output = message.content().stream()
                    .flatMap(block -> block.text().stream())
                    .map(text -> text.text())
                    .findFirst()
                    .orElseThrow(() -> new ExternalServiceException(HttpStatus.BAD_GATEWAY,
                            "Claude returned no insights"));
        } catch (AnthropicServiceException e) {
            log.warn("Claude API call failed: HTTP {}", e.statusCode());
            throw new ExternalServiceException(HttpStatus.BAD_GATEWAY,
                    "Claude API error (HTTP " + e.statusCode() + "); try again in a moment");
        } catch (AnthropicException e) {
            log.warn("Claude API call failed: {}", e.getMessage());
            throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "Couldn't reach the Claude API");
        }

        InsightsResponse response = new InsightsResponse(true, model, summary.month(),
                output.headline(), output.insights(), Instant.now());
        latestByOwner.put(ownerId, response);
        return response;
    }

    // The numbers Claude sees, as plain labelled lines. Aggregates only.
    static String describe(SummaryResponse s, List<BudgetProgress> budgets) {
        String c = s.baseCurrency();
        StringBuilder out = new StringBuilder();
        out.append("Currency: ").append(c).append('\n');
        out.append("Current month: ").append(s.month()).append(" (month to date)\n\n");
        out.append("Net worth: ").append(amount(s.netWorth()))
                .append(" (assets ").append(amount(s.totalAssets()))
                .append(", liabilities ").append(amount(s.totalLiabilities())).append(")\n");

        Map<String, BigDecimal> bySubtype = s.accounts().stream()
                .filter(a -> a.convertedBalance() != null)
                .collect(Collectors.groupingBy(a -> a.subtype().name().toLowerCase().replace('_', ' '),
                        Collectors.reducing(BigDecimal.ZERO, a -> a.convertedBalance(), BigDecimal::add)));
        out.append("Balances by account type (negative = owed): ");
        out.append(bySubtype.isEmpty() ? "none" : bySubtype.entrySet().stream()
                .map(e -> e.getKey() + " " + amount(e.getValue()))
                .collect(Collectors.joining(", ")));
        out.append("\n\n");

        out.append("This month: income ").append(amount(s.monthIncome()))
                .append(", spending ").append(amount(s.monthExpenses())).append('\n');
        out.append("Spending by category this month: ");
        out.append(s.monthSpendingByCategory().isEmpty() ? "none" : s.monthSpendingByCategory().stream()
                .map(t -> t.category().toLowerCase().replace('_', ' ') + " " + amount(t.amount()))
                .collect(Collectors.joining(", ")));
        out.append("\n\n");

        out.append("Monthly cash flow (income / spending / net):\n");
        s.cashflow().forEach(m -> out.append("- ").append(m.month()).append(": ")
                .append(amount(m.income())).append(" / ").append(amount(m.expenses()))
                .append(" / ").append(amount(m.net())).append('\n'));
        out.append('\n');

        out.append("Budgets this month: ");
        out.append(budgets.isEmpty() ? "none set" : budgets.stream()
                .map(b -> b.category().toLowerCase().replace('_', ' ') + " " + amount(b.spent()) + " of "
                        + amount(b.monthlyLimit()) + " " + b.currency() + " (" + b.percentUsed() + "%, "
                        + b.status().toLowerCase() + ")")
                .collect(Collectors.joining("; ")));
        out.append('\n');
        if (!s.unconvertedCurrencies().isEmpty()) {
            out.append("Not included (no exchange rate): ").append(String.join(", ", s.unconvertedCurrencies())).append('\n');
        }
        return out.toString();
    }

    private static String amount(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
