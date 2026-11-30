package io.github.jhipster.sample.service.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * Result of validating a CSV file against an account, nothing is saved.
 * {@code resultingBalance} = current balance + valid rows (+ duplicates when they are included).
 */
public record ImportPreviewDTO(
    List<ImportRowDTO> rows,
    int validCount,
    int invalidCount,
    int duplicateCount,
    BigDecimal resultingBalance
) implements Serializable {}
