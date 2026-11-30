package io.github.jhipster.sample.service.dto;

import java.util.List;

/**
 * Result of a CSV import preview. Nothing is stored on the server.
 *
 * @param rows every row of the file, in file order.
 * @param validCount number of VALID rows.
 * @param duplicateCount number of DUPLICATE rows.
 * @param errorCount number of ERROR rows.
 */
public record ImportPreviewDTO(List<ImportRowDTO> rows, long validCount, long duplicateCount, long errorCount) {}
