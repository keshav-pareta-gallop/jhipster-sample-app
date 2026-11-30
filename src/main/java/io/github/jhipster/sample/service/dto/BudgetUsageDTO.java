package io.github.jhipster.sample.service.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * How much of a {@link io.github.jhipster.sample.domain.Budget} its owner's operations have used.
 * {@code remaining} is negative and {@code percentUsed} above 100 when the budget is overspent.
 */
public record BudgetUsageDTO(
    Long budgetId,
    String label,
    String month,
    BigDecimal limit,
    BigDecimal spent,
    BigDecimal remaining,
    BigDecimal percentUsed
) implements Serializable {}
