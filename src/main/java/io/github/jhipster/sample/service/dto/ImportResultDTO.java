package io.github.jhipster.sample.service.dto;

/**
 * Result of a confirmed CSV import.
 *
 * @param imported number of operations created.
 * @param skipped number of submitted rows not imported (duplicates not included).
 */
public record ImportResultDTO(int imported, int skipped) {}
