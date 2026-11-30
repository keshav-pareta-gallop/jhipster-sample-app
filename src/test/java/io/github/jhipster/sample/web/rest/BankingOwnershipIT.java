package io.github.jhipster.sample.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Ownership (users only see/change their own accounts and operations, admins see all) and the overdraft rule
 * as seen through the REST API of {@link BankAccountResource} and {@link OperationResource}.
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "user")
class BankingOwnershipIT {

    private static final String ACCOUNTS = "/api/bank-accounts";
    private static final String OPERATIONS = "/api/operations";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager em;

    private BankAccount own;
    private BankAccount others;
    private Operation othersOperation;

    @BeforeEach
    void setUp() {
        User user = userRepository.findOneByLogin("user").orElseThrow();
        User admin = userRepository.findOneByLogin("admin").orElseThrow();
        own = bankAccountRepository.saveAndFlush(
            new BankAccount().name("own-it").balance(new BigDecimal("20.00")).overdraftLimit(new BigDecimal("100.00")).user(user)
        );
        others = bankAccountRepository.saveAndFlush(new BankAccount().name("others-it").balance(new BigDecimal("500.00")).user(admin));
        othersOperation = operationRepository.saveAndFlush(
            new Operation().date(Instant.parse("2026-11-01T00:00:00Z")).description("others-op").amount(BigDecimal.TEN).bankAccount(others)
        );
    }

    private BigDecimal balanceOf(BankAccount account) {
        em.flush();
        em.clear();
        return bankAccountRepository.findById(account.getId()).orElseThrow().getBalance();
    }

    private String operationJson(Long accountId, String amount) {
        return om.writeValueAsString(
            Map.of(
                "date",
                "2026-11-20T10:00:00Z",
                "description",
                "it",
                "amount",
                new BigDecimal(amount),
                "bankAccount",
                Map.of("id", accountId)
            )
        );
    }

    // ---- bank accounts -------------------------------------------------------------------------------------

    @Test
    void userListsOnlyOwnAccounts() throws Exception {
        mvc.perform(get(ACCOUNTS))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(own.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(others.getId().intValue()))));
    }

    @Test
    void otherUsersAccountIsNotFound() throws Exception {
        mvc.perform(get(ACCOUNTS + "/{id}", others.getId())).andExpect(status().isNotFound());

        BankAccount body = new BankAccount().name("hacked").balance(BigDecimal.ONE);
        body.setId(others.getId());
        mvc.perform(
            put(ACCOUNTS + "/{id}", others.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsBytes(body))
        ).andExpect(status().isNotFound());
        mvc.perform(
            patch(ACCOUNTS + "/{id}", others.getId())
                .contentType("application/merge-patch+json")
                .content(om.writeValueAsBytes(body))
        ).andExpect(status().isNotFound());
        mvc.perform(delete(ACCOUNTS + "/{id}", others.getId())).andExpect(status().isNotFound());

        BankAccount unchanged = bankAccountRepository.findById(others.getId()).orElseThrow();
        assertThat(unchanged.getName()).isEqualTo("others-it");
    }

    @Test
    void createdAccountIsOwnedByCurrentUserWithDefaultOverdraft() throws Exception {
        String json = om.writeValueAsString(Map.of("name", "new-it", "balance", 5));
        String response = mvc
            .perform(post(ACCOUNTS).contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.overdraftLimit").value(0))
            .andReturn()
            .getResponse()
            .getContentAsString();
        Long id = om.readTree(response).get("id").asLong();
        BankAccount created = bankAccountRepository.findOneWithEagerRelationships(id).orElseThrow();
        assertThat(created.getUser().getLogin()).isEqualTo("user");
        assertThat(created.getOverdraftLimit()).isEqualByComparingTo("0");
    }

    @Test
    void putWithoutOverdraftLimitKeepsIt() throws Exception {
        String json = om.writeValueAsString(Map.of("id", own.getId(), "name", "renamed", "balance", 20));
        mvc.perform(
            put(ACCOUNTS + "/{id}", own.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.overdraftLimit").value(100));
        em.flush();
        em.clear();
        BankAccount persisted = bankAccountRepository.findOneWithEagerRelationships(own.getId()).orElseThrow();
        assertThat(persisted.getOverdraftLimit()).isEqualByComparingTo("100");
        assertThat(persisted.getUser().getLogin()).isEqualTo("user");
    }

    @Test
    void loweringOverdraftBelowNegativeBalanceIsRejected() throws Exception {
        own.setBalance(new BigDecimal("-80.00"));
        bankAccountRepository.saveAndFlush(own);

        String json = om.writeValueAsString(Map.of("id", own.getId(), "overdraftLimit", 50));
        mvc.perform(
            patch(ACCOUNTS + "/{id}", own.getId())
                .contentType("application/merge-patch+json")
                .content(json)
        )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.overdraftbelowbalance"));

        String ok = om.writeValueAsString(Map.of("id", own.getId(), "overdraftLimit", 80));
        mvc.perform(
            patch(ACCOUNTS + "/{id}", own.getId())
                .contentType("application/merge-patch+json")
                .content(ok)
        ).andExpect(status().isOk());
    }

    @Test
    void negativeOverdraftLimitIsRejected() throws Exception {
        String json = om.writeValueAsString(Map.of("name", "neg-it", "balance", 5, "overdraftLimit", -1));
        mvc.perform(post(ACCOUNTS).contentType(MediaType.APPLICATION_JSON).content(json)).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin", authorities = { AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER })
    void adminSeesAllAccountsAndOperations() throws Exception {
        mvc.perform(get(ACCOUNTS))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(own.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(hasItem(others.getId().intValue())));
        mvc.perform(get(ACCOUNTS + "/{id}", own.getId())).andExpect(status().isOk());
        mvc.perform(get(OPERATIONS + "?size=2000"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(othersOperation.getId().intValue())));
        // admin may post on the user's account
        mvc.perform(post(OPERATIONS).contentType(MediaType.APPLICATION_JSON).content(operationJson(own.getId(), "5.00"))).andExpect(
            status().isCreated()
        );
        assertThat(balanceOf(own)).isEqualByComparingTo("25.00");
    }

    @Test
    @WithUnauthenticatedMockUser
    void unauthenticatedIsRejected() throws Exception {
        mvc.perform(get(ACCOUNTS)).andExpect(status().isUnauthorized());
        mvc.perform(get(OPERATIONS)).andExpect(status().isUnauthorized());
    }

    // ---- operations ----------------------------------------------------------------------------------------

    @Test
    void userListsOnlyOperationsOfOwnAccounts() throws Exception {
        Operation mine = operationRepository.saveAndFlush(
            new Operation().date(Instant.parse("2026-11-02T00:00:00Z")).description("mine").amount(BigDecimal.ONE).bankAccount(own)
        );
        mvc.perform(get(OPERATIONS + "?size=2000"))
            .andExpect(status().isOk())
            .andExpect(header().exists("X-Total-Count"))
            .andExpect(jsonPath("$.[*].id").value(hasItem(mine.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(othersOperation.getId().intValue()))));
        mvc.perform(get(OPERATIONS + "?eagerload=false&size=2000"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(othersOperation.getId().intValue()))));
    }

    @Test
    void otherUsersOperationIsNotFound() throws Exception {
        mvc.perform(get(OPERATIONS + "/{id}", othersOperation.getId())).andExpect(status().isNotFound());
        String json = om.writeValueAsString(
            Map.of("id", othersOperation.getId(), "date", "2026-11-20T10:00:00Z", "amount", 1, "bankAccount", Map.of("id", own.getId()))
        );
        mvc.perform(
            put(OPERATIONS + "/{id}", othersOperation.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
        ).andExpect(status().isNotFound());
        mvc.perform(
            patch(OPERATIONS + "/{id}", othersOperation.getId())
                .contentType("application/merge-patch+json")
                .content(json)
        ).andExpect(status().isNotFound());
        mvc.perform(delete(OPERATIONS + "/{id}", othersOperation.getId())).andExpect(status().isNotFound());
        assertThat(operationRepository.findById(othersOperation.getId())).isPresent();
    }

    @Test
    void postingOnOtherUsersAccountIsNotFound() throws Exception {
        long before = operationRepository.count();
        mvc.perform(post(OPERATIONS).contentType(MediaType.APPLICATION_JSON).content(operationJson(others.getId(), "-1.00"))).andExpect(
            status().isNotFound()
        );
        assertThat(operationRepository.count()).isEqualTo(before);
        assertThat(balanceOf(others)).isEqualByComparingTo("500.00");
    }

    @Test
    void operationWithoutAccountIsRejectedForUsers() throws Exception {
        String json = om.writeValueAsString(Map.of("date", "2026-11-20T10:00:00Z", "amount", 1));
        mvc.perform(post(OPERATIONS).contentType(MediaType.APPLICATION_JSON).content(json))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.bankaccountrequired"));
    }

    @Test
    void debitBeyondOverdraftIs422AndBalanceUnchanged() throws Exception {
        long before = operationRepository.count();
        mvc.perform(post(OPERATIONS).contentType(MediaType.APPLICATION_JSON).content(operationJson(own.getId(), "-140.00")))
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.message").value("error.insufficientfunds"))
            .andExpect(jsonPath("$.title").value("Insufficient funds"))
            .andExpect(
                jsonPath("$.detail").value(
                    "Insufficient funds: this operation would take the balance to -120.00, below the overdraft limit of 100.00."
                )
            )
            .andExpect(jsonPath("$.available").value(120.0));
        assertThat(operationRepository.count()).isEqualTo(before);
        assertThat(balanceOf(own)).isEqualByComparingTo("20.00");
    }

    @Test
    void debitWithinOverdraftAndCreditAdjustBalance() throws Exception {
        mvc.perform(post(OPERATIONS).contentType(MediaType.APPLICATION_JSON).content(operationJson(own.getId(), "-120.00"))).andExpect(
            status().isCreated()
        );
        assertThat(balanceOf(own)).isEqualByComparingTo("-100.00");
        mvc.perform(post(OPERATIONS).contentType(MediaType.APPLICATION_JSON).content(operationJson(own.getId(), "30.00"))).andExpect(
            status().isCreated()
        );
        assertThat(balanceOf(own)).isEqualByComparingTo("-70.00");
    }

    @Test
    void updateAndDeleteApplyDeltaThroughRest() throws Exception {
        String response = mvc
            .perform(post(OPERATIONS).contentType(MediaType.APPLICATION_JSON).content(operationJson(own.getId(), "-10.00")))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
        Long id = om.readTree(response).get("id").asLong();
        assertThat(balanceOf(own)).isEqualByComparingTo("10.00");

        String patchJson = om.writeValueAsString(Map.of("id", id, "amount", -15));
        mvc.perform(
            patch(OPERATIONS + "/{id}", id)
                .contentType("application/merge-patch+json")
                .content(patchJson)
        ).andExpect(status().isOk());
        assertThat(balanceOf(own)).isEqualByComparingTo("5.00");

        mvc.perform(delete(OPERATIONS + "/{id}", id)).andExpect(status().isNoContent());
        assertThat(balanceOf(own)).isEqualByComparingTo("20.00");
    }

    @Test
    void putKeepsReadOnlyFields() throws Exception {
        Operation generated = operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.parse("2026-11-03T00:00:00Z"))
                .description("transfer leg")
                .amount(new BigDecimal("-5.00"))
                .bankAccount(own)
                .occurrenceDate(LocalDate.of(2026, 11, 3))
                .transferRef("11111111-2222-3333-4444-555555555555")
        );
        String json = om.writeValueAsString(
            Map.of(
                "id",
                generated.getId(),
                "date",
                "2026-11-03T00:00:00Z",
                "description",
                "renamed",
                "amount",
                -5,
                "bankAccount",
                Map.of("id", own.getId()),
                "transferRef",
                "ignored"
            )
        );
        mvc.perform(
            put(OPERATIONS + "/{id}", generated.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.transferRef").value("11111111-2222-3333-4444-555555555555"));
        em.flush();
        em.clear();
        Operation persisted = operationRepository.findById(generated.getId()).orElseThrow();
        assertThat(persisted.getDescription()).isEqualTo("renamed");
        assertThat(persisted.getTransferRef()).isEqualTo("11111111-2222-3333-4444-555555555555");
        assertThat(persisted.getOccurrenceDate()).isEqualTo(LocalDate.of(2026, 11, 3));
        // amount unchanged -> balance unchanged
        assertThat(balanceOf(own)).isEqualByComparingTo("20.00");
    }
}
