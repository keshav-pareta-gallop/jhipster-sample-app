package io.github.jhipster.sample.service.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/** Outcome of a confirmed CSV import. */
public record ImportResultDTO(int imported, int skippedDuplicates, BigDecimal newBalance) implements Serializable {}
