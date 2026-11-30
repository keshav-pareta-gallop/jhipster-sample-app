package io.github.jhipster.sample.service.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Request body of {@code POST /api/transfers}. The amount is validated by the service (&gt; 0, at most 2 decimals,
 * {@code error.invalidamount}); the description is optional (defaults to "Transfer to/from &lt;account&gt;").
 */
public record TransferRequestDTO(
    @NotNull Long fromAccountId,
    @NotNull Long toAccountId,
    BigDecimal amount,
    @Size(max = 255) String description
) implements Serializable {}
