package io.github.jhipster.sample.service;

import java.io.Serial;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.web.ErrorResponseException;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause;
import tech.jhipster.web.rest.errors.ProblemDetailWithCause.ProblemDetailWithCauseBuilder;

/**
 * A business rule violation raised by the service layer, rendered as an RFC 7807 problem with the same shape as
 * {@code BadRequestAlertException}: {@code message = "error.<errorKey>"}, {@code params = entityName} and the
 * human-readable message as {@code detail}.
 */
@SuppressWarnings("java:S110") // Inheritance tree of classes should not be too deep
public class BusinessRuleException extends ErrorResponseException {

    @Serial
    private static final long serialVersionUID = 1L;

    public static final String INSUFFICIENT_FUNDS = "insufficientfunds";
    public static final String ACCOUNT_NOT_FOUND = "accountnotfound";
    public static final String SAME_ACCOUNT = "sameaccount";
    public static final String INVALID_MONTH = "invalidmonth";
    public static final String DATE_RANGE = "daterange";
    public static final String ZERO_AMOUNT = "zeroamount";

    private static final URI PROBLEM_TYPE = URI.create("https://www.jhipster.tech/problem/problem-with-message");

    private final String entityName;

    private final String errorKey;

    private final String defaultMessage;

    public BusinessRuleException(HttpStatus status, String defaultMessage, String entityName, String errorKey) {
        super(
            status,
            ProblemDetailWithCauseBuilder.instance()
                .withStatus(status.value())
                .withType(PROBLEM_TYPE)
                .withTitle(defaultMessage)
                .withDetail(defaultMessage)
                .withProperty("message", "error." + errorKey)
                .withProperty("params", entityName)
                .build(),
            null
        );
        this.entityName = entityName;
        this.errorKey = errorKey;
        this.defaultMessage = defaultMessage;
    }

    public static BusinessRuleException badRequest(String defaultMessage, String entityName, String errorKey) {
        return new BusinessRuleException(HttpStatus.BAD_REQUEST, defaultMessage, entityName, errorKey);
    }

    public static BusinessRuleException notFound(String defaultMessage, String entityName, String errorKey) {
        return new BusinessRuleException(HttpStatus.NOT_FOUND, defaultMessage, entityName, errorKey);
    }

    public String getEntityName() {
        return entityName;
    }

    public String getErrorKey() {
        return errorKey;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }

    public ProblemDetailWithCause getProblemDetailWithCause() {
        return (ProblemDetailWithCause) this.getBody();
    }
}
