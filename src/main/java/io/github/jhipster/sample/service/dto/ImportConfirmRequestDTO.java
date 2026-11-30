package io.github.jhipster.sample.service.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Body of {@code POST /api/bank-accounts/{id}/operations/import/confirm}.
 *
 * @param rows the rows to import (VALID and DUPLICATE rows of the preview); any ERROR row rejects the request.
 * @param includeDuplicates whether DUPLICATE rows are imported too; optional, false when omitted.
 */
public record ImportConfirmRequestDTO(@NotNull @Size(max = 5000) List<ImportRowInputDTO> rows, Boolean includeDuplicates) {
    /**
     * @return whether DUPLICATE rows are imported too (false when omitted).
     */
    public boolean includesDuplicates() {
        return Boolean.TRUE.equals(includeDuplicates);
    }
}
