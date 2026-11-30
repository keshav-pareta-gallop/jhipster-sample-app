package io.github.jhipster.sample.service;

import java.io.Serial;

/**
 * A business rule of the banking services was violated by the request
 * (same account transfer, invalid amount, invalid month, ...).
 * Translated to a {@code 400} problem whose {@code message} is the i18n key {@link #getErrorKey()}.
 */
public class BankingRuleException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String errorKey;

    /**
     * @param errorKey i18n key, e.g. {@code error.sameaccount} (see {@code ErrorConstants}).
     * @param message human readable message, used as problem title/detail.
     */
    public BankingRuleException(String errorKey, String message) {
        super(message);
        this.errorKey = errorKey;
    }

    public String getErrorKey() {
        return errorKey;
    }
}
