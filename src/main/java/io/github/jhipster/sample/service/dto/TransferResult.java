package io.github.jhipster.sample.service.dto;

import io.github.jhipster.sample.domain.Operation;
import java.math.BigDecimal;

/**
 * Result of a transfer: the paired debit and credit sharing {@code transferRef}, and both new balances.
 *
 * @param transferRef the UUID shared by both operations.
 * @param debit the operation posted on the source account (negative amount).
 * @param credit the operation posted on the target account (positive amount).
 * @param fromBalance the new balance of the source account.
 * @param toBalance the new balance of the target account.
 */
public record TransferResult(String transferRef, Operation debit, Operation credit, BigDecimal fromBalance, BigDecimal toBalance) {}
