package io.github.jhipster.sample.service.dto;

/**
 * A row sent back for confirmation, with the raw values returned by the preview. The server validates it again.
 *
 * @param line the line number in the file.
 * @param date the raw date.
 * @param description the raw description.
 * @param amount the raw amount.
 * @param labels the raw labels, separated by {@code |}.
 */
public record ImportRowInputDTO(Integer line, String date, String description, String amount, String labels) {}
