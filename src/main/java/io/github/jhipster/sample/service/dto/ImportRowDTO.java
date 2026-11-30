package io.github.jhipster.sample.service.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * One row of a CSV import preview. {@code date}/{@code amount} are {@code null} when they could not be parsed.
 * {@code errors} lists every problem of an {@code INVALID} row, or the duplicate reason of a {@code DUPLICATE} row.
 */
public record ImportRowDTO(
    int line,
    LocalDate date,
    String description,
    BigDecimal amount,
    List<String> labels,
    Status status,
    List<String> errors
) implements Serializable {
    public enum Status {
        VALID,
        INVALID,
        DUPLICATE,
    }
}
