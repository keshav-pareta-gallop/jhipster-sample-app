package io.github.jhipster.sample.service.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Result of a successful transfer: the shared reference, both legs and both resulting balances.
 */
public record TransferResultDTO(
    String transferRef,
    OperationSummaryDTO debitOperation,
    OperationSummaryDTO creditOperation,
    BigDecimal fromBalance,
    BigDecimal toBalance
) implements Serializable {}
