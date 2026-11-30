package io.github.jhipster.sample.service.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/**
 * Request body of {@code POST /api/transfers}: move {@code amount} from one account to another account of the same owner.
 *
 * @param fromAccountId the account to debit.
 * @param toAccountId the account to credit.
 * @param amount a positive amount with at most 2 decimals.
 * @param description optional; defaults to "Transfer to/from &lt;account name&gt;".
 */
public record TransferRequest(
    @NotNull Long fromAccountId,
    @NotNull Long toAccountId,
    @NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 19, fraction = 2) BigDecimal amount,
    @Size(max = 255) String description
) {}
