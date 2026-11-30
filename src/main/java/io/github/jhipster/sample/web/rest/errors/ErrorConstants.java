package io.github.jhipster.sample.web.rest.errors;

import java.net.URI;

public final class ErrorConstants {

    public static final String ERR_CONCURRENCY_FAILURE = "error.concurrencyFailure";
    public static final String ERR_VALIDATION = "error.validation";
    public static final String ERR_INSUFFICIENT_FUNDS = "error.insufficientfunds";
    public static final String ERR_SAME_ACCOUNT = "error.sameaccount";
    public static final String ERR_DIFFERENT_OWNERS = "error.differentowners";
    public static final String ERR_INVALID_AMOUNT = "error.invalidamount";
    public static final String ERR_INVALID_MONTH = "error.invalidmonth";
    public static final String ERR_CSV_INVALID = "error.csvinvalid";
    public static final String ERR_OVERDRAFT_BELOW_BALANCE = "error.overdraftbelowbalance";
    public static final String ERR_NEGATIVE_OVERDRAFT = "error.negativeoverdraft";
    public static final String ERR_BANK_ACCOUNT_REQUIRED = "error.bankaccountrequired";
    public static final String ERR_NON_ZERO_AMOUNT = "error.nonzeroamount";
    public static final String ERR_INVALID_DATE_RANGE = "error.invaliddaterange";
    public static final String PROBLEM_BASE_URL = "https://www.jhipster.tech/problem";
    public static final URI DEFAULT_TYPE = URI.create(PROBLEM_BASE_URL + "/problem-with-message");
    public static final URI CONSTRAINT_VIOLATION_TYPE = URI.create(PROBLEM_BASE_URL + "/constraint-violation");
    public static final URI INVALID_PASSWORD_TYPE = URI.create(PROBLEM_BASE_URL + "/invalid-password");
    public static final URI EMAIL_ALREADY_USED_TYPE = URI.create(PROBLEM_BASE_URL + "/email-already-used");
    public static final URI INSUFFICIENT_FUNDS_TYPE = URI.create(PROBLEM_BASE_URL + "/insufficient-funds");
    public static final URI LOGIN_ALREADY_USED_TYPE = URI.create(PROBLEM_BASE_URL + "/login-already-used");

    private ErrorConstants() {}
}
