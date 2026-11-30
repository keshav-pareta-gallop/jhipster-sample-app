package io.github.jhipster.sample.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the statement, export and CSV import endpoints of {@link BankAccountResource}.
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = BankAccountStatementResourceIT.OWNER)
class BankAccountStatementResourceIT {

    static final String OWNER = "statement-owner";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private EntityManager em;

    @Autowired
    private MockMvc mockMvc;

    private BankAccount account;
    private BankAccount foreign;

    @BeforeEach
    void setUp() {
        User owner = createUser(OWNER);
        User other = createUser("statement-other");
        account = bankAccountRepository.saveAndFlush(new BankAccount().name("Main").balance(new BigDecimal("1240.50")).user(owner));
        foreign = bankAccountRepository.saveAndFlush(new BankAccount().name("Other").balance(BigDecimal.TEN).user(other));
        Label housing = labelRepository.saveAndFlush(new Label().label("statement-housing"));

        operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.parse("2026-11-01T00:00:00Z"))
                .description("Rent")
                .amount(new BigDecimal("-950.00"))
                .bankAccount(account)
                .labels(new HashSet<>(Set.of(housing)))
        );
        operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.parse("2026-11-28T00:00:00Z"))
                .description("Salary")
                .amount(new BigDecimal("3200.00"))
                .bankAccount(account)
        );
        operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.parse("2026-12-01T00:00:00Z"))
                .description("Later")
                .amount(new BigDecimal("-100.00"))
                .bankAccount(account)
        );
        em.flush();
        em.clear();
    }

    private User createUser(String login) {
        User user = UserResourceIT.createEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        return userRepository.saveAndFlush(user);
    }

    @Test
    void getStatement() throws Exception {
        mockMvc
            .perform(get("/api/bank-accounts/{id}/statement", account.getId()).param("month", "2026-11"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.account.id").value(account.getId().intValue()))
            .andExpect(jsonPath("$.account.name").value("Main"))
            .andExpect(jsonPath("$.month").value("2026-11"))
            // closing = 1240.50 - (-100.00 in December); opening = closing - 2250.00
            .andExpect(jsonPath("$.closingBalance").value(1340.5))
            .andExpect(jsonPath("$.openingBalance").value(-909.5))
            .andExpect(jsonPath("$.totalCredits").value(3200.0))
            .andExpect(jsonPath("$.totalDebits").value(-950.0))
            .andExpect(jsonPath("$.operations.length()").value(2))
            .andExpect(jsonPath("$.operations[0].description").value("Rent"))
            .andExpect(jsonPath("$.operations[0].labels[0].label").value("statement-housing"))
            .andExpect(jsonPath("$.operations[1].description").value("Salary"))
            .andExpect(jsonPath("$.labelTotals.length()").value(2))
            .andExpect(jsonPath("$.labelTotals[0].label").value("statement-housing"))
            .andExpect(jsonPath("$.labelTotals[0].debits").value(-950.0))
            .andExpect(jsonPath("$.labelTotals[0].count").value(1))
            .andExpect(jsonPath("$.labelTotals[1].label").value("Unlabelled"))
            .andExpect(jsonPath("$.labelTotals[1].labelId").doesNotExist())
            .andExpect(jsonPath("$.labelTotals[1].net").value(3200.0));
    }

    @Test
    void getStatementOfAFutureMonthIsEmpty() throws Exception {
        mockMvc
            .perform(get("/api/bank-accounts/{id}/statement", account.getId()).param("month", "2099-01"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations.length()").value(0))
            .andExpect(jsonPath("$.openingBalance").value(1240.5))
            .andExpect(jsonPath("$.closingBalance").value(1240.5));
    }

    @Test
    void getStatementWithAnInvalidMonthIsRejected() throws Exception {
        mockMvc
            .perform(get("/api/bank-accounts/{id}/statement", account.getId()).param("month", "2026-13"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.invalidmonth"));
    }

    @Test
    void exportStatement() throws Exception {
        String csv = mockMvc
            .perform(get("/api/bank-accounts/{id}/statement/export", account.getId()).param("month", "2026-11").accept("text/csv"))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", startsWith("text/csv")))
            .andExpect(header().string("Content-Type", containsString("UTF-8")))
            .andExpect(header().string("Content-Disposition", containsString("attachment")))
            .andExpect(header().string("Content-Disposition", containsString("statement-" + account.getId() + "-2026-11.csv")))
            .andReturn()
            .getResponse()
            .getContentAsString(StandardCharsets.UTF_8);

        assertThat(csv).startsWith("date,description,amount,labels,balance");
        assertThat(csv).contains("2026-11-01T00:00:00Z,Rent,-950.00,statement-housing,-1859.50");
        assertThat(csv).contains("Closing balance,,,1340.50");
    }

    @Test
    void previewAndConfirmImport() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
            "file",
            "operations.csv",
            "text/csv",
            "date,description,amount,labels\n2026-11-28,salary,3200.00,\n2026-11-29,Bakery,-6.40,\n2026-11-30,Bad,\"1,5\",\n".getBytes(
                StandardCharsets.UTF_8
            )
        );
        long before = operationRepository.count();

        mockMvc
            .perform(multipart("/api/bank-accounts/{id}/operations/import/preview", account.getId()).file(file))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.validCount").value(1))
            .andExpect(jsonPath("$.duplicateCount").value(1))
            .andExpect(jsonPath("$.errorCount").value(1))
            .andExpect(jsonPath("$.rows[0].status").value("DUPLICATE"))
            .andExpect(jsonPath("$.rows[1].status").value("VALID"))
            .andExpect(jsonPath("$.rows[1].line").value(3))
            .andExpect(jsonPath("$.rows[2].status").value("ERROR"))
            .andExpect(jsonPath("$.rows[2].errors[0].field").value("amount"));
        assertThat(operationRepository.count()).isEqualTo(before);

        String body =
            "{\"includeDuplicates\":false,\"rows\":[" +
            "{\"line\":2,\"date\":\"2026-11-28\",\"description\":\"salary\",\"amount\":\"3200.00\",\"labels\":\"\"}," +
            "{\"line\":3,\"date\":\"2026-11-29\",\"description\":\"Bakery\",\"amount\":\"-6.40\",\"labels\":\"\"}]}";
        mockMvc
            .perform(
                post("/api/bank-accounts/{id}/operations/import/confirm", account.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.imported").value(1))
            .andExpect(jsonPath("$.skipped").value(1));

        em.flush();
        em.clear();
        assertThat(operationRepository.count()).isEqualTo(before + 1);
        assertThat(bankAccountRepository.findById(account.getId()).orElseThrow().getBalance()).isEqualByComparingTo("1234.10");
    }

    @Test
    void confirmWithAnInvalidRowIsRejected() throws Exception {
        String body = "{\"rows\":[{\"line\":2,\"date\":\"2026-11-29\",\"description\":\"Bad\",\"amount\":\"1,5\",\"labels\":\"\"}]}";

        mockMvc
            .perform(
                post("/api/bank-accounts/{id}/operations/import/confirm", account.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.invalidrows"));
    }

    @Test
    void anotherUsersAccountIsNotFoundOnEveryEndpoint() throws Exception {
        long before = operationRepository.count();

        mockMvc
            .perform(get("/api/bank-accounts/{id}/statement", foreign.getId()).param("month", "2026-11"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("error.accountnotfound"));
        mockMvc
            .perform(get("/api/bank-accounts/{id}/statement/export", foreign.getId()).param("month", "2026-11"))
            .andExpect(status().isNotFound());
        mockMvc
            .perform(
                multipart("/api/bank-accounts/{id}/operations/import/preview", foreign.getId()).file(
                    new MockMultipartFile("file", "o.csv", "text/csv", "date,description,amount,labels\n".getBytes(StandardCharsets.UTF_8))
                )
            )
            .andExpect(status().isNotFound());
        mockMvc
            .perform(
                post("/api/bank-accounts/{id}/operations/import/confirm", foreign.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"rows\":[{\"line\":2,\"date\":\"2026-11-29\",\"description\":\"x\",\"amount\":\"1.00\",\"labels\":\"\"}]}")
            )
            .andExpect(status().isNotFound());

        assertThat(operationRepository.count()).isEqualTo(before);
    }

    @Test
    @WithMockUser(username = "admin", authorities = "ROLE_ADMIN")
    void adminCanReadAnyStatement() throws Exception {
        mockMvc
            .perform(get("/api/bank-accounts/{id}/statement", foreign.getId()).param("month", "2026-11"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.account.name").value("Other"));
    }
}
