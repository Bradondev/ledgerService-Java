package com.Brandon.ledger_service.fx;

import com.Brandon.ledger_service.exception.BadRequestException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@RestController
@RequestMapping("/api/fx")
public class FxController {

    private final ExchangeRateService exchangeRateService;

    public FxController(ExchangeRateService exchangeRateService) {
        this.exchangeRateService = exchangeRateService;
    }

    // GET /api/fx/latest?base=USD&symbols=EUR,GBP
    @GetMapping("/latest")
    public ResponseEntity<ExchangeRateService.Rates> latest(@RequestParam(defaultValue = "USD") String base,
                                                            @RequestParam(required = false) String symbols) {
        ExchangeRateService.Rates rates = exchangeRateService.latest(base);
        if (symbols == null || symbols.isBlank()) {
            return ResponseEntity.ok(rates);
        }
        Map<String, BigDecimal> filtered = new TreeMap<>();
        Arrays.stream(symbols.split(",")).map(s -> s.trim().toUpperCase(Locale.ROOT))
                .filter(rates.rates()::containsKey)
                .forEach(s -> filtered.put(s, rates.rates().get(s)));
        return ResponseEntity.ok(new ExchangeRateService.Rates(rates.base(), rates.date(), filtered));
    }

    // GET /api/fx/convert?amount=100&from=EUR&to=USD
    @GetMapping("/convert")
    public ResponseEntity<ConversionResponse> convert(@RequestParam BigDecimal amount,
                                                      @RequestParam String from,
                                                      @RequestParam String to) {
        ExchangeRateService.Rates rates = exchangeRateService.latest(to);
        BigDecimal converted = exchangeRateService.convert(amount, from, rates);
        if (converted == null) {
            throw new BadRequestException("Unsupported currency: " + from);
        }
        return ResponseEntity.ok(new ConversionResponse(amount, from.toUpperCase(Locale.ROOT),
                converted.setScale(2, RoundingMode.HALF_UP), rates.base(), rates.date()));
    }

    public record ConversionResponse(BigDecimal amount, String from, BigDecimal converted, String to, LocalDate rateDate) {
    }
}
