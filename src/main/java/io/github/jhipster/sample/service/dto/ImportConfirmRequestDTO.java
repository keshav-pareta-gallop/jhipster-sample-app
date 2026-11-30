package io.github.jhipster.sample.service.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Rows the client confirms (sent back from the preview). They are re-validated server-side;
 * duplicates are skipped unless {@code includeDuplicates} is true.
 */
public record ImportConfirmRequestDTO(List<Row> rows, Boolean includeDuplicates) implements Serializable {
    /** {@code includeDuplicates} is optional and defaults to {@code false}. */
    public boolean shouldIncludeDuplicates() {
        return Boolean.TRUE.equals(includeDuplicates);
    }

    public record Row(LocalDate date, String description, BigDecimal amount, List<String> labels) implements Serializable {}
}
