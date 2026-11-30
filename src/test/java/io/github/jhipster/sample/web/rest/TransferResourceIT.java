package io.github.jhipster.sample.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for the {@link TransferResource} REST controller.
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = TransferResourceIT.OWNER)
class TransferResourceIT {

    static final String OWNER = "transfer-resource-owner";

    private static final String ENTITY_API_URL = "/api/transfers";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private EntityManager em;

    @Autowired
    private MockMvc restTransferMockMvc;

    private BankAccount main;
    private BankAccount savings;
    private BankAccount foreign;

    @BeforeEach
    void setUp() {
        User owner = createUser(OWNER);
        User other = createUser("transfer-resource-other");
        main = bankAccountRepository.saveAndFlush(
            new BankAccount().name("Main").balance(new BigDecimal("100.00")).overdraftLimit(new BigDecimal("50.00")).user(owner)
        );
        savings = bankAccountRepository.saveAndFlush(new BankAccount().name("Savings").balance(new BigDecimal("10.00")).user(owner));
        foreign = bankAccountRepository.saveAndFlush(new BankAccount().name("Other").balance(new BigDecimal("10.00")).user(other));
    }

    private User createUser(String login) {
        User user = UserResourceIT.createEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        return userRepository.saveAndFlush(user);
    }

    private ResultActions postTransfer(String json) throws Exception {
        return restTransferMockMvc.perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String body(Long from, Long to, String amount) {
        return "{\"fromAccountId\":" + from + ",\"toAccountId\":" + to + ",\"amount\":" + amount + "}";
    }

    private void assertNothingChanged(long operationsBefore) {
        em.flush();
        em.clear();
        assertThat(operationRepository.count()).isEqualTo(operationsBefore);
        assertThat(bankAccountRepository.findById(main.getId()).orElseThrow().getBalance()).isEqualByComparingTo("100.00");
        assertThat(bankAccountRepository.findById(savings.getId()).orElseThrow().getBalance()).isEqualByComparingTo("10.00");
        assertThat(bankAccountRepository.findById(foreign.getId()).orElseThrow().getBalance()).isEqualByComparingTo("10.00");
    }

    @Test
    void createTransfer() throws Exception {
        postTransfer(
            "{\"fromAccountId\":" + main.getId() + ",\"toAccountId\":" + savings.getId() + ",\"amount\":25.50,\"description\":\"Saving\"}"
        )
            .andExpect(status().isCreated())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(header().string("X-jhipsterSampleApplicationApp-alert", "jhipsterSampleApplicationApp.transfer.created"))
            .andExpect(jsonPath("$.transferRef").isString())
            .andExpect(jsonPath("$.debit.amount").value(-25.5))
            .andExpect(jsonPath("$.debit.bankAccount.id").value(main.getId().intValue()))
            .andExpect(jsonPath("$.debit.description").value("Saving"))
            .andExpect(jsonPath("$.credit.amount").value(25.5))
            .andExpect(jsonPath("$.credit.bankAccount.id").value(savings.getId().intValue()))
            .andExpect(jsonPath("$.fromBalance").value(74.5))
            .andExpect(jsonPath("$.toBalance").value(35.5));

        em.flush();
        em.clear();
        assertThat(bankAccountRepository.findById(main.getId()).orElseThrow().getBalance()).isEqualByComparingTo("74.50");
        assertThat(bankAccountRepository.findById(savings.getId()).orElseThrow().getBalance()).isEqualByComparingTo("35.50");
    }

    @Test
    void createTransferWithoutDescription() throws Exception {
        postTransfer(body(savings.getId(), main.getId(), "10"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.debit.description").value("Transfer to Main"))
            .andExpect(jsonPath("$.credit.description").value("Transfer from Savings"))
            .andExpect(jsonPath("$.fromBalance").value(0))
            .andExpect(jsonPath("$.toBalance").value(110));
    }

    @Test
    void insufficientFundsIsRejected() throws Exception {
        long before = operationRepository.count();

        // balance 100 + overdraft 50 = 150 available
        postTransfer(body(main.getId(), savings.getId(), "150.01"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.insufficientfunds"))
            .andExpect(jsonPath("$.detail").value("Operation would take balance of 'Main' to -50.01, below the overdraft limit of -50.00."))
            .andExpect(header().string("X-jhipsterSampleApplicationApp-error", "error.insufficientfunds"));

        assertNothingChanged(before);
    }

    @Test
    void sameAccountIsRejected() throws Exception {
        long before = operationRepository.count();

        postTransfer(body(main.getId(), main.getId(), "1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.sameaccount"));

        assertNothingChanged(before);
    }

    @Test
    void anotherUsersAccountIsNotFound() throws Exception {
        long before = operationRepository.count();

        postTransfer(body(foreign.getId(), main.getId(), "1"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("error.accountnotfound"));
        postTransfer(body(main.getId(), foreign.getId(), "1"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("error.accountnotfound"));

        assertNothingChanged(before);
    }

    @Test
    void invalidAmountsAreRejected() throws Exception {
        long before = operationRepository.count();

        for (String amount : new String[] { "0", "-5", "1.234", "null" }) {
            postTransfer(body(main.getId(), savings.getId(), amount))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("error.validation"));
        }

        assertNothingChanged(before);
    }

    @Test
    void accountIdsAreRequired() throws Exception {
        postTransfer("{\"toAccountId\":" + savings.getId() + ",\"amount\":1}").andExpect(status().isBadRequest());
        postTransfer("{\"fromAccountId\":" + main.getId() + ",\"amount\":1}").andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin", authorities = "ROLE_ADMIN")
    void adminCannotTransferBetweenDifferentOwners() throws Exception {
        long before = operationRepository.count();

        postTransfer(body(main.getId(), foreign.getId(), "1"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("error.accountnotfound"));

        assertNothingChanged(before);
    }
}
