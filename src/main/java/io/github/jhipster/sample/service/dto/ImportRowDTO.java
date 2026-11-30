package io.github.jhipster.sample.service.dto;

import java.util.List;

/**
 * A previewed CSV import row: the raw cell values as read from the file, its status and its errors.
 *
 * @param line the line number in the file (the header is line 1).
 * @param date the raw date.
 * @param description the raw description.
 * @param amount the raw amount.
 * @param labels the raw labels, separated by {@code |}.
 * @param status VALID, DUPLICATE or ERROR.
 * @param errors the field errors of an ERROR row.
 * @param duplicateOfOperationId for a DUPLICATE of an existing operation: its id.
 * @param duplicateOfLine for a DUPLICATE of an earlier row of the file: that row's line.
 */
public record ImportRowDTO(
    Integer line,
    String date,
    String description,
    String amount,
    String labels,
    ImportRowStatus status,
    List<ImportFieldErrorDTO> errors,
    Long duplicateOfOperationId,
    Integer duplicateOfLine
) {}
