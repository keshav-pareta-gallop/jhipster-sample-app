package io.github.jhipster.sample.service.dto;

import java.math.BigDecimal;

/**
 * Totals of one label in a statement month. An operation with several labels counts toward each of them; operations
 * without a label are grouped under "Unlabelled" ({@code labelId} null).
 *
 * @param labelId the label id, null for "Unlabelled".
 * @param label the label text.
 * @param credits sum of the positive amounts.
 * @param debits sum of the negative amounts (zero or negative).
 * @param net credits + debits.
 * @param count number of operations.
 */
public record LabelTotalDTO(Long labelId, String label, BigDecimal credits, BigDecimal debits, BigDecimal net, long count) {}
