package io.github.jhipster.sample.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure usage math for a {@link io.github.jhipster.sample.domain.Budget}.
 * <ul>
 *     <li>a {@code null} spent counts as 0;</li>
 *     <li>{@code remaining = limit - spent} (may be negative);</li>
 *     <li>{@code percentUsed = spent / limit * 100}, rounded HALF_UP to 2 decimals, not capped at 100.</li>
 * </ul>
 */
public final class BudgetUsageCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private BudgetUsageCalculator() {}

    public record Result(BigDecimal spent, BigDecimal remaining, BigDecimal percentUsed) {}

    public static Result compute(BigDecimal limit, BigDecimal spent) {
        if (limit == null || limit.signum() <= 0) {
            throw new IllegalArgumentException("Budget limit must be greater than 0");
        }
        BigDecimal actualSpent = spent == null ? BigDecimal.ZERO : spent;
        BigDecimal remaining = limit.subtract(actualSpent);
        BigDecimal percentUsed = actualSpent.multiply(HUNDRED).divide(limit, 2, RoundingMode.HALF_UP);
        return new Result(actualSpent, remaining, percentUsed);
    }
}
