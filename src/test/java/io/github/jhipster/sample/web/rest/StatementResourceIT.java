package io.github.jhipster.sample.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.service.StatementService;
import io.github.jhipster.sample.service.dto.StatementDTO;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the monthly statement ({@link StatementService} and
 * {@code GET /api/bank-accounts/{id}/statement}).
 * <p>
 * Pinned data for March 2024 (app zone), account balance 1000.00:
 * <pre>
 *  2024-02-28 23:59:59  -50.00  [alpha]          before the month
 *  2024-03-01 00:00:00 +200.00  [alpha, beta]    first instant of the month (included)
 *  2024-03-15 12:00:00  -30.00  [alpha]
 *  2024-03-20 08:00:00  -20.00  []
 *  2024-03-31 23:59:59  +10.00  []
 *  2024-04-01 00:00:00  -40.00  [beta]           first instant of next month (excluded)
 *  now                   +5.00  []               after the month
 * </pre>
 * Σ(since Mar 1) = 125 → opening 875.00; Σ(March) = 160 → closing 1035.00; credits 210.00; debits -50.00.
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "user")
class StatementResourceIT {

    private static final String API = "/api/bank-accounts/{id}/statement";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private StatementService statementService;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private Clock clock;

    private BankAccount account;
    private BankAccount others;
    private Label alpha;
    private Label beta;

    @BeforeEach
    void setUp() {
        User user = userRepository.findOneByLogin("user").orElseThrow();
        User admin = userRepository.findOneByLogin("admin").orElseThrow();
        account = bankAccountRepository.saveAndFlush(new BankAccount().name("statement-it").balance(new BigDecimal("1000.00")).user(user));
        others = bankAccountRepository.saveAndFlush(new BankAccount().name("statement-others").balance(BigDecimal.TEN).user(admin));
        alpha = labelRepository.saveAndFlush(new Label().label("zz-stmt-alpha"));
        beta = labelRepository.saveAndFlush(new Label().label("zz-stmt-beta"));

        op("2024-02-28T23:59:59", "-50.00", "feb", alpha);
        op("2024-03-01T00:00:00", "200.00", "salary", alpha, beta);
        op("2024-03-15T12:00:00", "-30.00", "groceries", alpha);
        op("2024-03-20T08:00:00", "-20.00", "cash");
        op("2024-03-31T23:59:59", "10.00", "refund");
        op("2024-04-01T00:00:00", "-40.00", "april", beta);
        operationRepository.saveAndFlush(
            new Operation().date(Instant.now(clock)).description("today").amount(new BigDecimal("5.00")).bankAccount(account)
        );
    }

    private void op(String localDateTime, String amount, String description, Label... labels) {
        Instant date = LocalDateTime.parse(localDateTime).atZone(clock.getZone()).toInstant();
        operationRepository.saveAndFlush(
            new Operation()
                .date(date)
                .description(description)
                .amount(new BigDecimal(amount))
                .bankAccount(account)
                .labels(new HashSet<>(Set.of(labels)))
        );
    }

    @Test
    void statementComputesOpeningClosingAndTotals() throws Exception {
        mvc.perform(get(API, account.getId()).param("month", "2024-03"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accountId").value(account.getId()))
            .andExpect(jsonPath("$.accountName").value("statement-it"))
            .andExpect(jsonPath("$.month").value("2024-03"))
            .andExpect(jsonPath("$.openingBalance").value(875.0))
            .andExpect(jsonPath("$.closingBalance").value(1035.0))
            .andExpect(jsonPath("$.totalCredits").value(210.0))
            .andExpect(jsonPath("$.totalDebits").value(-50.0))
            .andExpect(jsonPath("$.operations", hasSize(4)))
            .andExpect(jsonPath("$.operations[0].description").value("salary"))
            .andExpect(jsonPath("$.operations[0].labels[0].label").value("zz-stmt-alpha"))
            .andExpect(jsonPath("$.operations[0].labels[1].label").value("zz-stmt-beta"))
            .andExpect(jsonPath("$.operations[1].description").value("groceries"))
            .andExpect(jsonPath("$.operations[2].description").value("cash"))
            .andExpect(jsonPath("$.operations[3].description").value("refund"))
            .andExpect(jsonPath("$.operations[3].recurringOperation").doesNotExist());
    }

    @Test
    void labelTotalsCountMultiLabelOperationsTowardEachLabelAndGroupUnlabelled() throws Exception {
        mvc.perform(get(API, account.getId()).param("month", "2024-03"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.labelTotals", hasSize(3)))
            .andExpect(jsonPath("$.labelTotals[0].labelId").value(alpha.getId()))
            .andExpect(jsonPath("$.labelTotals[0].label").value("zz-stmt-alpha"))
            .andExpect(jsonPath("$.labelTotals[0].credits").value(200.0))
            .andExpect(jsonPath("$.labelTotals[0].debits").value(-30.0))
            .andExpect(jsonPath("$.labelTotals[0].net").value(170.0))
            .andExpect(jsonPath("$.labelTotals[1].labelId").value(beta.getId()))
            .andExpect(jsonPath("$.labelTotals[1].credits").value(200.0))
            .andExpect(jsonPath("$.labelTotals[1].debits").value(0.0))
            .andExpect(jsonPath("$.labelTotals[1].net").value(200.0))
            .andExpect(jsonPath("$.labelTotals[2].labelId").doesNotExist())
            .andExpect(jsonPath("$.labelTotals[2].label").value("Unlabelled"))
            .andExpect(jsonPath("$.labelTotals[2].credits").value(10.0))
            .andExpect(jsonPath("$.labelTotals[2].debits").value(-20.0))
            .andExpect(jsonPath("$.labelTotals[2].net").value(-10.0));
    }

    @Test
    void closingMinusOpeningEqualsSumOfMonthAmountsAndMonthsChain() {
        for (String m : new String[] { "2024-01", "2024-02", "2024-03", "2024-04", "2999-01" }) {
            StatementDTO s = statementService.statement(account.getId(), YearMonth.parse(m));
            BigDecimal sum = s
                .operations()
                .stream()
                .map(o -> o.amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(s.closingBalance().subtract(s.openingBalance())).as(m).isEqualByComparingTo(sum);
            assertThat(s.totalCredits().add(s.totalDebits())).as(m).isEqualByComparingTo(sum);
            assertThat(s.openingBalance().scale()).isEqualTo(2);
            assertThat(s.closingBalance().scale()).isEqualTo(2);
        }
        StatementDTO feb = statementService.statement(account.getId(), YearMonth.of(2024, 2));
        StatementDTO mar = statementService.statement(account.getId(), YearMonth.of(2024, 3));
        StatementDTO apr = statementService.statement(account.getId(), YearMonth.of(2024, 4));
        assertThat(feb.openingBalance()).isEqualByComparingTo("925.00");
        assertThat(feb.closingBalance()).isEqualByComparingTo(mar.openingBalance());
        assertThat(mar.closingBalance()).isEqualByComparingTo(apr.openingBalance());
        assertThat(apr.closingBalance()).isEqualByComparingTo("995.00");
        assertThat(apr.labelTotals()).extracting(StatementDTO.LabelTotalDTO::label).containsExactly("zz-stmt-beta");
    }

    @Test
    void futureMonthIsEmptyWithOpeningEqualToClosing() throws Exception {
        mvc.perform(get(API, account.getId()).param("month", "2999-01"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.openingBalance").value(1000.0))
            .andExpect(jsonPath("$.closingBalance").value(1000.0))
            .andExpect(jsonPath("$.totalCredits").value(0.0))
            .andExpect(jsonPath("$.totalDebits").value(0.0))
            .andExpect(jsonPath("$.operations", hasSize(0)))
            .andExpect(jsonPath("$.labelTotals", hasSize(0)));
    }

    @Test
    void badOrMissingMonthIsRejected() throws Exception {
        for (String month : new String[] { "2024-13", "2024-3", "March", "2024-03-01", "" }) {
            mvc.perform(get(API, account.getId()).param("month", month))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("error.invalidmonth"));
        }
        mvc.perform(get(API, account.getId()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.invalidmonth"));
    }

    @Test
    void anotherUsersAccountIsNotFound() throws Exception {
        mvc.perform(get(API, others.getId()).param("month", "2024-03")).andExpect(status().isNotFound());
        mvc.perform(get(API, Long.MAX_VALUE).param("month", "2024-03")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "admin", authorities = { AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER })
    void adminSeesAnyAccountStatement() throws Exception {
        mvc.perform(get(API, account.getId()).param("month", "2024-03"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.closingBalance").value(1035.0));
    }

    @Test
    @WithUnauthenticatedMockUser
    void unauthenticatedIsRejected() throws Exception {
        mvc.perform(get(API, account.getId()).param("month", "2024-03")).andExpect(status().isUnauthorized());
    }
}
