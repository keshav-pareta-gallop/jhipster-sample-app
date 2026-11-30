package io.github.jhipster.sample.service.dto;

import io.github.jhipster.sample.domain.Operation;
import java.math.BigDecimal;
import java.util.List;

/**
 * Monthly statement of a bank account. The month is cut in UTC: {@code [YYYY-MM-01T00:00Z, first day of next month)}.
 * <p>
 * {@code closingBalance = balance - sum(operations dated after the month)}, {@code openingBalance = closingBalance -
 * sum(operations of the month)}. All amounts have scale 2.
 *
 * @param account the account.
 * @param month the month, {@code YYYY-MM}.
 * @param openingBalance the balance at the start of the month.
 * @param closingBalance the balance at the end of the month.
 * @param totalCredits sum of the positive amounts of the month.
 * @param totalDebits sum of the negative amounts of the month (zero or negative).
 * @param operations the operations of the month, oldest first.
 * @param labelTotals totals per label.
 */
public record StatementDTO(
    StatementAccountDTO account,
    String month,
    BigDecimal openingBalance,
    BigDecimal closingBalance,
    BigDecimal totalCredits,
    BigDecimal totalDebits,
    List<Operation> operations,
    List<LabelTotalDTO> labelTotals
) {}
