package com.Brandon.ledger_service.budget;

import com.Brandon.ledger_service.budget.dto.BudgetProgress;
import com.Brandon.ledger_service.budget.dto.BudgetRequest;
import com.Brandon.ledger_service.common.TimeRanges;
import com.Brandon.ledger_service.events.LedgerEvent;
import com.Brandon.ledger_service.exception.BadRequestException;
import com.Brandon.ledger_service.exception.ConflictException;
import com.Brandon.ledger_service.exception.ExternalServiceException;
import com.Brandon.ledger_service.exception.ResourceNotFoundException;
import com.Brandon.ledger_service.fx.ExchangeRateService;
import com.Brandon.ledger_service.transaction.Categories;
import com.Brandon.ledger_service.transaction.Transaction;
import com.Brandon.ledger_service.transaction.TransactionRepository;
import com.Brandon.ledger_service.transaction.TransactionType;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BudgetService {

    private final BudgetRepository budgetRepository;
    private final TransactionRepository transactionRepository;
    private final ExchangeRateService exchangeRateService;
    private final ApplicationEventPublisher events;

    public BudgetService(BudgetRepository budgetRepository,
                         TransactionRepository transactionRepository,
                         ExchangeRateService exchangeRateService,
                         ApplicationEventPublisher events) {
        this.budgetRepository = budgetRepository;
        this.transactionRepository = transactionRepository;
        this.exchangeRateService = exchangeRateService;
        this.events = events;
    }

    @Transactional
    public BudgetProgress create(UUID ownerId, BudgetRequest request) {
        if (request.category() == null) {
            throw new BadRequestException("category is required");
        }
        String category = Categories.normalize(request.category());
        if (category.equals(Categories.INCOME) || category.equals(Categories.TRANSFER)) {
            throw new BadRequestException("Budgets are for spending categories");
        }
        if (budgetRepository.existsByOwnerIdAndCategory(ownerId, category)) {
            throw new ConflictException("You already have a budget for " + category);
        }
        Budget budget = budgetRepository.save(new Budget(ownerId, category, request.monthlyLimit(),
                request.currency() != null ? request.currency() : "USD"));
        return progressFor(List.of(budget), ownerId, TimeRanges.currentMonth()).getFirst();
    }

    public List<BudgetProgress> list(UUID ownerId, YearMonth month) {
        return progressFor(budgetRepository.findByOwnerIdOrderByCategoryAsc(ownerId), ownerId, month);
    }

    public BudgetProgress get(UUID ownerId, UUID id, YearMonth month) {
        return progressFor(List.of(requireOwned(ownerId, id)), ownerId, month).getFirst();
    }

    @Transactional
    public BudgetProgress update(UUID ownerId, UUID id, BudgetRequest request) {
        Budget budget = requireOwned(ownerId, id);
        budget.setMonthlyLimit(request.monthlyLimit());
        if (request.currency() != null) {
            budget.setCurrency(request.currency());
        }
        // A raised limit may no longer be exceeded; allow a fresh alert.
        budget.setLastAlertedMonth(null);
        return progressFor(List.of(budget), ownerId, TimeRanges.currentMonth()).getFirst();
    }

    @Transactional
    public void delete(UUID ownerId, UUID id) {
        budgetRepository.delete(requireOwned(ownerId, id));
    }

    // Called after expenses are recorded. Sends at most one budget.exceeded
    // event per budget per month, however many transactions follow.
    @Transactional
    public void checkAlerts(UUID ownerId) {
        YearMonth month = TimeRanges.currentMonth();
        List<Budget> budgets = budgetRepository.findByOwnerIdOrderByCategoryAsc(ownerId);
        List<BudgetProgress> progress = progressFor(budgets, ownerId, month);
        for (int i = 0; i < budgets.size(); i++) {
            Budget budget = budgets.get(i);
            BudgetProgress p = progress.get(i);
            if ("OVER".equals(p.status()) && !month.toString().equals(budget.getLastAlertedMonth())) {
                budget.setLastAlertedMonth(month.toString());
                events.publishEvent(new LedgerEvent(ownerId, "budget.exceeded", Map.of(
                        "budgetId", budget.getId(),
                        "category", budget.getCategory(),
                        "spent", p.spent(),
                        "monthlyLimit", p.monthlyLimit(),
                        "currency", p.currency())));
            }
        }
    }

    private List<BudgetProgress> progressFor(List<Budget> budgets, UUID ownerId, YearMonth month) {
        if (budgets.isEmpty()) {
            return List.of();
        }
        List<Transaction> expenses = transactionRepository.findActivity(ownerId, List.of(TransactionType.EXPENSE),
                TimeRanges.startOf(month), TimeRanges.endOf(month));

        // Spending is summed per budget currency, converting via Frankfurter
        // when the expense was in a different currency.
        Map<String, ExchangeRateService.Rates> ratesByCurrency = new HashMap<>();
        return budgets.stream().map(budget -> {
            BigDecimal spent = BigDecimal.ZERO;
            for (Transaction t : expenses) {
                if (!budget.getCategory().equals(t.getCategory())) {
                    continue;
                }
                BigDecimal amount = t.getAmount();
                if (!t.getCurrency().equals(budget.getCurrency())) {
                    amount = convertOrNull(amount, t.getCurrency(), budget.getCurrency(), ratesByCurrency);
                    if (amount == null) {
                        continue;
                    }
                }
                spent = spent.add(amount);
            }
            BigDecimal limit = budget.getMonthlyLimit();
            int percent = spent.multiply(BigDecimal.valueOf(100)).divide(limit, 0, RoundingMode.HALF_UP).intValue();
            String status = percent > 100 ? "OVER" : percent >= 80 ? "WARNING" : "OK";
            return new BudgetProgress(budget.getId(), budget.getCategory(), limit.setScale(2, RoundingMode.HALF_UP),
                    budget.getCurrency(), month.toString(), spent.setScale(2, RoundingMode.HALF_UP),
                    limit.subtract(spent).setScale(2, RoundingMode.HALF_UP), percent, status);
        }).toList();
    }

    private BigDecimal convertOrNull(BigDecimal amount, String from, String to,
                                     Map<String, ExchangeRateService.Rates> cache) {
        try {
            ExchangeRateService.Rates rates = cache.computeIfAbsent(to, exchangeRateService::latest);
            return exchangeRateService.convert(amount, from, rates);
        } catch (ExternalServiceException e) {
            return null;
        }
    }

    private Budget requireOwned(UUID ownerId, UUID id) {
        return budgetRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Budget", id));
    }
}
