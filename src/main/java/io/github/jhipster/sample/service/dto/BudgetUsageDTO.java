package io.github.jhipster.sample.service.dto;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Usage of one {@link io.github.jhipster.sample.domain.Budget}: limit, amount spent in the budget month,
 * remaining amount (may be negative) and percent used (not capped at 100).
 */
public record BudgetUsageDTO(
    Long budgetId,
    LabelRef label,
    String month,
    BigDecimal limit,
    BigDecimal spent,
    BigDecimal remaining,
    BigDecimal percentUsed
) implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    /** Minimal label reference: id and label text. */
    public record LabelRef(Long id, String label) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }
}
