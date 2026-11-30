package io.github.jhipster.sample.service;

import java.io.Serial;

/**
 * Thrown by {@link BudgetService} when a budget breaks a business rule.
 * The REST layer turns it into a 400 with {@code error.<errorKey>}.
 */
public class BudgetValidationException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public static final String BUDGET_EXISTS = "budgetexists";
    public static final String MONTH_INVALID = "monthinvalid";
    public static final String LIMIT_INVALID = "limitinvalid";
    public static final String LABEL_INVALID = "labelinvalid";
    public static final String USER_INVALID = "userinvalid";

    private final String errorKey;

    public BudgetValidationException(String message, String errorKey) {
        super(message);
        this.errorKey = errorKey;
    }

    public String getErrorKey() {
        return errorKey;
    }
}
