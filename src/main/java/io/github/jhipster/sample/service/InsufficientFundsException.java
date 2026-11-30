package io.github.jhipster.sample.service;

import java.io.Serial;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Thrown when a debit would take an account's balance below minus its overdraft limit.
 * Translated to a {@code 422} problem with message key {@code error.insufficientfunds}.
 */
public class InsufficientFundsException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long bankAccountId;
    private final BigDecimal resultingBalance;
    private final BigDecimal overdraftLimit;
    private final BigDecimal available;

    public InsufficientFundsException(Long bankAccountId, BigDecimal resultingBalance, BigDecimal overdraftLimit, BigDecimal available) {
        super(
            "Insufficient funds: this operation would take the balance to " +
                scale(resultingBalance).toPlainString() +
                ", below the overdraft limit of " +
                scale(overdraftLimit).toPlainString() +
                "."
        );
        this.bankAccountId = bankAccountId;
        this.resultingBalance = scale(resultingBalance);
        this.overdraftLimit = scale(overdraftLimit);
        this.available = scale(available);
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_EVEN);
    }

    public Long getBankAccountId() {
        return bankAccountId;
    }

    public BigDecimal getResultingBalance() {
        return resultingBalance;
    }

    public BigDecimal getOverdraftLimit() {
        return overdraftLimit;
    }

    /** Amount that could still be debited before the call: balance + overdraft limit. */
    public BigDecimal getAvailable() {
        return available;
    }
}
