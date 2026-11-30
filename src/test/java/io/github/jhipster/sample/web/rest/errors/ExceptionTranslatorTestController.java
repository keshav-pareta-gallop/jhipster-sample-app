package io.github.jhipster.sample.web.rest.errors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import io.github.jhipster.sample.service.BudgetValidationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/exception-translator-test")
public class ExceptionTranslatorTestController {

    @GetMapping("/concurrency-failure")
    public void concurrencyFailure() {
        throw new ConcurrencyFailureException("test concurrency failure");
    }

    @PostMapping("/method-argument")
    public void methodArgument(@Valid @RequestBody TestDTO testDTO) {
        // empty method
    }

    @GetMapping("/missing-servlet-request-part")
    public void missingServletRequestPartException(@RequestPart("part") String part) {
        // empty method
    }

    @GetMapping("/missing-servlet-request-parameter")
    public void missingServletRequestParameterException(@RequestParam("param") String param) {
        // empty method
    }

    @GetMapping("/access-denied")
    public void accessdenied() {
        throw new AccessDeniedException("test access denied!");
    }

    @GetMapping("/unauthorized")
    public void unauthorized() {
        throw new BadCredentialsException("test authentication failed!");
    }

    @GetMapping("/response-status")
    public void exceptionWithResponseStatus() {
        throw new TestResponseStatusException();
    }

    @GetMapping("/internal-server-error")
    public void internalServerError() {
        throw new RuntimeException();
    }

    @GetMapping("/budget-unique-violation")
    public void budgetUniqueViolation() {
        // H2 reports the constraint name in upper case; PostgreSQL in lower case
        throw new DataIntegrityViolationException(
            "could not execute statement",
            new RuntimeException("Unique index or primary key violation: \"PUBLIC.UX_BUDGET__USER_LABEL_MONTH_INDEX_7 ON PUBLIC.BUDGET\"")
        );
    }

    @GetMapping("/other-integrity-violation")
    public void otherIntegrityViolation() {
        throw new DataIntegrityViolationException("could not execute statement", new RuntimeException("fk_operation__bank_account_id"));
    }

    @GetMapping("/budget-validation")
    public void budgetValidation() {
        throw new BudgetValidationException("A budget needs an existing label", BudgetValidationException.LABEL_NOT_FOUND_KEY);
    }

    public static class TestDTO {

        @NotNull
        private String test;

        public String getTest() {
            return test;
        }

        public void setTest(String test) {
            this.test = test;
        }
    }

    @ResponseStatus(value = HttpStatus.BAD_REQUEST, reason = "test response status")
    @SuppressWarnings("serial")
    public static class TestResponseStatusException extends RuntimeException {}
}
