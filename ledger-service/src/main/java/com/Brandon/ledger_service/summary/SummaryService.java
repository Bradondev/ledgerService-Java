package com.Brandon.ledger_service.summary;

import com.Brandon.ledger_service.account.Account;
import com.Brandon.ledger_service.account.AccountService;
import com.Brandon.ledger_service.account.AccountType;
import com.Brandon.ledger_service.common.TimeRanges;
import com.Brandon.ledger_service.exception.ExternalServiceException;
import com.Brandon.ledger_service.fx.ExchangeRateService;
import com.Brandon.ledger_service.summary.dto.NetWorthPoint;
import com.Brandon.ledger_service.summary.dto.SummaryResponse;
import com.Brandon.ledger_service.transaction.Transaction;
import com.Brandon.ledger_service.transaction.TransactionRepository;
import com.Brandon.ledger_service.transaction.TransactionType;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.*;

// The "all my accounts in one place" view: every account, from every bank,
// converted into one currency and rolled up into net worth and cash flow.
@Service
public class SummaryService {

    private final AccountService accountService;
    private final TransactionRepository transactionRepository;
    private final ExchangeRateService exchangeRateService;

    public SummaryService(AccountService accountService,
                          TransactionRepository transactionRepository,
                          ExchangeRateService exchangeRateService) {
        this.accountService = accountService;
        this.transactionRepository = transactionRepository;
        this.exchangeRateService = exchangeRateService;
    }

    public SummaryResponse summarize(UUID ownerId, String baseCurrency, int cashflowMonths) {
        Converter fx = new Converter(baseCurrency);
        List<Account> accounts = accountService.visibleAccounts(ownerId, false);
        Map<UUID, BigDecimal> balances = accountService.balancesAsOf(accounts, Instant.now());

        BigDecimal assets = BigDecimal.ZERO;
        BigDecimal liabilities = BigDecimal.ZERO;
        List<SummaryResponse.AccountSlice> slices = new ArrayList<>();
        Map<String, BigDecimal> byInstitution = new TreeMap<>();
        Map<String, Integer> countByInstitution = new HashMap<>();

        for (Account a : accounts) {
            BigDecimal balance = balances.getOrDefault(a.getId(), BigDecimal.ZERO);
            BigDecimal converted = fx.convert(balance, a.getCurrency());
            slices.add(new SummaryResponse.AccountSlice(a.getId(), a.getName(), a.getAccountType(), a.getSubtype(),
                    a.getInstitution(), a.getCurrency(), money(balance), converted == null ? null : money(converted)));
            if (converted == null) {
                continue;
            }
            if (a.getAccountType() == AccountType.LIABILITY) {
                liabilities = liabilities.add(converted.negate());
            } else {
                assets = assets.add(converted);
            }
            String institution = a.getInstitution() != null ? a.getInstitution() : "Other";
            byInstitution.merge(institution, converted, BigDecimal::add);
            countByInstitution.merge(institution, 1, Integer::sum);
        }

        // --- Cash flow: income vs expenses per month ---
        YearMonth current = TimeRanges.currentMonth();
        int months = Math.max(1, Math.min(cashflowMonths, 24));
        YearMonth first = current.minusMonths(months - 1L);
        List<Transaction> activity = transactionRepository.findActivity(ownerId,
                List.of(TransactionType.INCOME, TransactionType.EXPENSE),
                TimeRanges.startOf(first), TimeRanges.endOf(current));

        Map<YearMonth, BigDecimal[]> flow = new TreeMap<>();
        for (int i = 0; i < months; i++) {
            flow.put(first.plusMonths(i), new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        Map<String, BigDecimal> spendingByCategory = new HashMap<>();
        for (Transaction t : activity) {
            BigDecimal amount = fx.convert(t.getAmount(), t.getCurrency());
            if (amount == null) {
                continue;
            }
            YearMonth ym = YearMonth.from(t.getOccurredAt().atZone(ZoneOffset.UTC));
            BigDecimal[] bucket = flow.get(ym);
            if (bucket == null) {
                continue;
            }
            if (t.getType() == TransactionType.INCOME) {
                bucket[0] = bucket[0].add(amount);
            } else {
                bucket[1] = bucket[1].add(amount);
                if (ym.equals(current)) {
                    spendingByCategory.merge(t.getCategory() != null ? t.getCategory() : "OTHER", amount, BigDecimal::add);
                }
            }
        }

        List<SummaryResponse.MonthCashflow> cashflow = flow.entrySet().stream()
                .map(e -> new SummaryResponse.MonthCashflow(e.getKey().toString(), money(e.getValue()[0]),
                        money(e.getValue()[1]), money(e.getValue()[0].subtract(e.getValue()[1]))))
                .toList();
        SummaryResponse.MonthCashflow thisMonth = cashflow.getLast();

        List<SummaryResponse.CategoryTotal> categories = spendingByCategory.entrySet().stream()
                .sorted(Map.Entry.<String, BigDecimal>comparingByValue().reversed())
                .map(e -> new SummaryResponse.CategoryTotal(e.getKey(), money(e.getValue())))
                .toList();

        List<SummaryResponse.InstitutionTotal> institutions = byInstitution.entrySet().stream()
                .map(e -> new SummaryResponse.InstitutionTotal(e.getKey(), money(e.getValue()), countByInstitution.get(e.getKey())))
                .toList();

        return new SummaryResponse(fx.base, money(assets.subtract(liabilities)), money(assets), money(liabilities),
                slices, institutions, current.toString(), thisMonth.income(), thisMonth.expenses(), categories,
                cashflow, fx.rateDate(), List.copyOf(fx.unconverted), Instant.now());
    }

    // Net worth at each month end, recomputed from the ledger (so it reflects
    // back-dated and reversed transactions too).
    public List<NetWorthPoint> netWorthHistory(UUID ownerId, String baseCurrency, int months) {
        Converter fx = new Converter(baseCurrency);
        List<Account> accounts = accountService.visibleAccounts(ownerId, false);
        List<NetWorthPoint> points = new ArrayList<>();
        for (Instant asOf : TimeRanges.monthEnds(months)) {
            Map<UUID, BigDecimal> balances = accountService.balancesAsOf(accounts, asOf);
            BigDecimal assets = BigDecimal.ZERO;
            BigDecimal liabilities = BigDecimal.ZERO;
            for (Account a : accounts) {
                BigDecimal converted = fx.convert(balances.getOrDefault(a.getId(), BigDecimal.ZERO), a.getCurrency());
                if (converted == null) {
                    continue;
                }
                if (a.getAccountType() == AccountType.LIABILITY) {
                    liabilities = liabilities.add(converted.negate());
                } else {
                    assets = assets.add(converted);
                }
            }
            points.add(new NetWorthPoint(asOf, money(assets.subtract(liabilities)), money(assets), money(liabilities)));
        }
        return points;
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    // Fetches rates lazily: a user whose accounts are all in their base
    // currency never triggers a call to the exchange-rate API.
    private final class Converter {
        private final String base;
        private final Set<String> unconverted = new TreeSet<>();
        private ExchangeRateService.Rates rates;
        private boolean ratesFailed;

        Converter(String base) {
            this.base = base.toUpperCase(Locale.ROOT);
        }

        BigDecimal convert(BigDecimal amount, String currency) {
            if (currency.equalsIgnoreCase(base)) {
                return amount;
            }
            if (rates == null && !ratesFailed) {
                try {
                    rates = exchangeRateService.latest(base);
                } catch (ExternalServiceException e) {
                    ratesFailed = true;
                }
            }
            BigDecimal converted = rates == null ? null : exchangeRateService.convert(amount, currency, rates);
            if (converted == null) {
                unconverted.add(currency);
            }
            return converted;
        }

        java.time.LocalDate rateDate() {
            return rates == null ? null : rates.date();
        }
    }
}
