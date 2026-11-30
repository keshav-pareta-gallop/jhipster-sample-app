package io.github.jhipster.sample.service;

import java.io.Serial;

/**
 * Thrown by {@link BudgetService} when a budget breaks a business rule.
 * Translated to a 400 problem with message {@code error.<errorKey>} by the web layer's ExceptionTranslator.
 */
public class BudgetValidationException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public static final String BUDGET_EXISTS_KEY = "budgetexists";
    public static final String BUDGET_EXISTS_MESSAGE = "A budget for this label and month already exists";
    public static final String LABEL_NOT_FOUND_KEY = "labelnotfound";

    private final String errorKey;

    public BudgetValidationException(String message, String errorKey) {
        super(message);
        this.errorKey = errorKey;
    }

    public static BudgetValidationException budgetExists() {
        return new BudgetValidationException(BUDGET_EXISTS_MESSAGE, BUDGET_EXISTS_KEY);
    }

    public String getErrorKey() {
        return errorKey;
    }
}
