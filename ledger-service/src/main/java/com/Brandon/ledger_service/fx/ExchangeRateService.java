package com.Brandon.ledger_service.fx;

import com.Brandon.ledger_service.exception.ExternalServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Public API: Frankfurter (https://frankfurter.dev), free and keyless,
// publishing European Central Bank reference rates. Used to add up accounts
// held in different currencies into one net-worth figure.
@Service
public class ExchangeRateService {

    // ECB rates update once per working day, so an hour of caching costs
    // nothing in accuracy and keeps us well within fair use.
    private static final Duration CACHE_TTL = Duration.ofHours(1);

    private final RestClient restClient;
    private final Map<String, CachedRates> cache = new ConcurrentHashMap<>();

    public ExchangeRateService(@Value("${app.fx.base-url}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    // Rates for 1 unit of `base`, e.g. base=USD -> {"EUR": 0.91, ...}.
    public Rates latest(String base) {
        String key = base.toUpperCase(Locale.ROOT);
        CachedRates cached = cache.get(key);
        if (cached != null && cached.fetchedAt().plus(CACHE_TTL).isAfter(Instant.now())) {
            return cached.rates();
        }
        try {
            FrankfurterResponse response = restClient.get()
                    .uri(uri -> uri.path("/latest").queryParam("base", key).build())
                    .retrieve()
                    .body(FrankfurterResponse.class);
            if (response == null || response.rates() == null) {
                throw new ExternalServiceException(HttpStatus.BAD_GATEWAY, "Empty response from exchange-rate API");
            }
            Rates rates = new Rates(response.base(), response.date(), response.rates());
            cache.put(key, new CachedRates(rates, Instant.now()));
            return rates;
        } catch (RestClientException e) {
            throw new ExternalServiceException(HttpStatus.BAD_GATEWAY,
                    "Exchange-rate API unavailable or currency unsupported: " + key);
        }
    }

    // Converts using rates fetched for the *target* currency. Returns null if
    // the source currency isn't covered (e.g. crypto), so callers can flag it
    // instead of silently counting it as zero.
    public BigDecimal convert(BigDecimal amount, String from, Rates ratesForTarget) {
        if (from.equalsIgnoreCase(ratesForTarget.base())) {
            return amount;
        }
        BigDecimal rate = ratesForTarget.rates().get(from.toUpperCase(Locale.ROOT));
        if (rate == null || rate.signum() == 0) {
            return null;
        }
        return amount.divide(rate, MathContext.DECIMAL64);
    }

    public record Rates(String base, LocalDate date, Map<String, BigDecimal> rates) {
    }

    record FrankfurterResponse(BigDecimal amount, String base, LocalDate date, Map<String, BigDecimal> rates) {
    }

    private record CachedRates(Rates rates, Instant fetchedAt) {
    }
}
