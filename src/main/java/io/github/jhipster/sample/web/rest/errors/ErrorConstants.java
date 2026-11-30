package io.github.jhipster.sample.web.rest.errors;

import io.github.jhipster.sample.service.BusinessRuleException;
import java.net.URI;

public final class ErrorConstants {

    public static final String ERR_CONCURRENCY_FAILURE = "error.concurrencyFailure";
    public static final String ERR_VALIDATION = "error.validation";
    // Business rule error keys (rendered as "error.<key>"), raised through BusinessRuleException.
    public static final String ERR_KEY_INSUFFICIENT_FUNDS = BusinessRuleException.INSUFFICIENT_FUNDS;
    public static final String ERR_KEY_ACCOUNT_NOT_FOUND = BusinessRuleException.ACCOUNT_NOT_FOUND;
    public static final String ERR_KEY_SAME_ACCOUNT = BusinessRuleException.SAME_ACCOUNT;
    public static final String ERR_KEY_INVALID_MONTH = BusinessRuleException.INVALID_MONTH;
    public static final String ERR_KEY_DATE_RANGE = BusinessRuleException.DATE_RANGE;
    public static final String ERR_KEY_ZERO_AMOUNT = BusinessRuleException.ZERO_AMOUNT;
    public static final String PROBLEM_BASE_URL = "https://www.jhipster.tech/problem";
    public static final URI DEFAULT_TYPE = URI.create(PROBLEM_BASE_URL + "/problem-with-message");
    public static final URI CONSTRAINT_VIOLATION_TYPE = URI.create(PROBLEM_BASE_URL + "/constraint-violation");
    public static final URI INVALID_PASSWORD_TYPE = URI.create(PROBLEM_BASE_URL + "/invalid-password");
    public static final URI EMAIL_ALREADY_USED_TYPE = URI.create(PROBLEM_BASE_URL + "/email-already-used");
    public static final URI LOGIN_ALREADY_USED_TYPE = URI.create(PROBLEM_BASE_URL + "/login-already-used");

    private ErrorConstants() {}
}
