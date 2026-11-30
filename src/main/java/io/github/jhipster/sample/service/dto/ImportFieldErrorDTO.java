package io.github.jhipster.sample.service.dto;

/**
 * A validation error on one field of a CSV import row.
 *
 * @param field the column ({@code date}, {@code description}, {@code amount} or {@code labels}).
 * @param message what is wrong.
 */
public record ImportFieldErrorDTO(String field, String message) {}
