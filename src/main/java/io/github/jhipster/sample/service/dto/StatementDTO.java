package io.github.jhipster.sample.service.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * Monthly statement of a bank account. {@code month} is {@code YYYY-MM}; debits are negative sums.
 * Invariant: {@code closingBalance - openingBalance = totalCredits + totalDebits}.
 * In {@code labelTotals} an operation with several labels counts toward each of them; operations without a label
 * are grouped in the "Unlabelled" bucket ({@code labelId = null}), listed last.
 */
public record StatementDTO(
    Long accountId,
    String accountName,
    String month,
    BigDecimal openingBalance,
    BigDecimal closingBalance,
    BigDecimal totalCredits,
    BigDecimal totalDebits,
    List<OperationSummaryDTO> operations,
    List<LabelTotalDTO> labelTotals
) implements Serializable {
    public record LabelTotalDTO(
        Long labelId,
        String label,
        BigDecimal credits,
        BigDecimal debits,
        BigDecimal net
    ) implements Serializable {}
}
