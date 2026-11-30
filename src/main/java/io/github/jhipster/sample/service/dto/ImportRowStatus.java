package io.github.jhipster.sample.service.dto;

/**
 * Validation status of a CSV import row.
 */
public enum ImportRowStatus {
    /** Will be imported. */
    VALID,
    /** Same account, UTC day, amount and description as an existing operation or an earlier row; skipped unless included. */
    DUPLICATE,
    /** Invalid; never imported. */
    ERROR,
}
