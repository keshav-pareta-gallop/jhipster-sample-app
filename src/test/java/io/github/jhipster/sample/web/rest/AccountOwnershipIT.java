package io.github.jhipster.sample.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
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
 * Ownership of bank accounts and operations: users only see and change their own data (404 otherwise), admins see all.
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class AccountOwnershipIT {

    private static final String OWNER_A = "owner-a";
    private static final String OWNER_B = "owner-b";

    @Autowired
    private ObjectMapper om;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private EntityManager em;

    @Autowired
    private MockMvc mockMvc;

    private BankAccount accountA;
    private BankAccount accountB;
    private Operation operationA;
    private Operation operationB;

    @BeforeEach
    void setUp() {
        User userA = createUser(OWNER_A);
        User userB = createUser(OWNER_B);
        accountA = bankAccountRepository.saveAndFlush(new BankAccount().name("A main").balance(new BigDecimal("100.00")).user(userA));
        accountB = bankAccountRepository.saveAndFlush(new BankAccount().name("B main").balance(new BigDecimal("200.00")).user(userB));
        operationA = operationRepository.saveAndFlush(
            new Operation().date(Instant.parse("2026-11-01T00:00:00Z")).description("A op").amount(BigDecimal.ONE).bankAccount(accountA)
        );
        operationB = operationRepository.saveAndFlush(
            new Operation().date(Instant.parse("2026-11-01T00:00:00Z")).description("B op").amount(BigDecimal.TEN).bankAccount(accountB)
        );
    }

    private User createUser(String login) {
        User user = UserResourceIT.createEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        return userRepository.saveAndFlush(user);
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void userSeesOnlyOwnAccounts() throws Exception {
        mockMvc
            .perform(get("/api/bank-accounts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(accountA.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(accountB.getId().intValue()))));
        mockMvc.perform(get("/api/bank-accounts/{id}", accountA.getId())).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void userGets404OnAnotherUsersAccount() throws Exception {
        mockMvc.perform(get("/api/bank-accounts/{id}", accountB.getId())).andExpect(status().isNotFound());

        BankAccount update = new BankAccount().id(accountB.getId()).name("hijacked").balance(BigDecimal.ZERO);
        mockMvc
            .perform(
                put("/api/bank-accounts/{id}", accountB.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(update))
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("error.accountnotfound"));
        mockMvc
            .perform(
                patch("/api/bank-accounts/{id}", accountB.getId())
                    .contentType("application/merge-patch+json")
                    .content(om.writeValueAsBytes(update))
            )
            .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/bank-accounts/{id}", accountB.getId())).andExpect(status().isNotFound());

        em.flush();
        em.clear();
        assertThat(bankAccountRepository.findById(accountB.getId()).orElseThrow().getName()).isEqualTo("B main");
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void missingAccountLooksTheSameAsAForeignOne() throws Exception {
        mockMvc.perform(get("/api/bank-accounts/{id}", Long.MAX_VALUE)).andExpect(status().isNotFound());
        BankAccount update = new BankAccount().id(Long.MAX_VALUE).name("x").balance(BigDecimal.ZERO);
        mockMvc
            .perform(
                put("/api/bank-accounts/{id}", Long.MAX_VALUE).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(update))
            )
            .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void createdAccountIsOwnedByTheCaller() throws Exception {
        BankAccount created = om.readValue(
            mockMvc
                .perform(
                    post("/api/bank-accounts").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"A savings\",\"balance\":0}")
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overdraftLimit").value(0))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            BankAccount.class
        );

        assertThat(bankAccountRepository.findOneWithEagerRelationships(created.getId()).orElseThrow().getUser().getLogin()).isEqualTo(
            OWNER_A
        );
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void userSeesOnlyOperationsOfOwnAccounts() throws Exception {
        mockMvc
            .perform(get("/api/operations?sort=id,desc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(operationA.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(operationB.getId().intValue()))));
        mockMvc
            .perform(get("/api/operations?eagerload=false"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(operationB.getId().intValue()))));
        mockMvc.perform(get("/api/operations/{id}", operationA.getId())).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void userGets404OnAnotherUsersOperations() throws Exception {
        mockMvc.perform(get("/api/operations/{id}", operationB.getId())).andExpect(status().isNotFound());

        Operation update = new Operation().id(operationB.getId()).date(Instant.now()).amount(BigDecimal.ONE);
        mockMvc
            .perform(
                put("/api/operations/{id}", operationB.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(update))
            )
            .andExpect(status().isNotFound());
        mockMvc
            .perform(
                patch("/api/operations/{id}", operationB.getId())
                    .contentType("application/merge-patch+json")
                    .content(om.writeValueAsBytes(update))
            )
            .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/operations/{id}", operationB.getId())).andExpect(status().isNotFound());

        em.flush();
        em.clear();
        assertThat(operationRepository.findById(operationB.getId())).isPresent();
        assertThat(bankAccountRepository.findById(accountB.getId()).orElseThrow().getBalance()).isEqualByComparingTo("200.00");
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void userCannotPostAnOperationOnAnotherUsersAccount() throws Exception {
        long before = operationRepository.count();
        Operation operation = new Operation()
            .date(Instant.now())
            .amount(new BigDecimal("-1.00"))
            .bankAccount(new BankAccount().id(accountB.getId()));

        mockMvc
            .perform(post("/api/operations").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(operation)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("error.accountnotfound"));

        assertThat(operationRepository.count()).isEqualTo(before);
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void postedOperationUpdatesBalanceAndOverdraftBreachIsRejected() throws Exception {
        Operation debit = new Operation().date(Instant.now()).description("Rent").amount(new BigDecimal("-60.00")).bankAccount(accountA);
        mockMvc
            .perform(post("/api/operations").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(debit)))
            .andExpect(status().isCreated());
        em.flush();
        em.clear();
        assertThat(bankAccountRepository.findById(accountA.getId()).orElseThrow().getBalance()).isEqualByComparingTo("40.00");

        Operation tooBig = new Operation().date(Instant.now()).description("TV").amount(new BigDecimal("-40.01")).bankAccount(accountA);
        mockMvc
            .perform(post("/api/operations").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(tooBig)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.insufficientfunds"))
            .andExpect(jsonPath("$.detail").value("Operation would take balance of 'A main' to -0.01, below the overdraft limit of 0.00."))
            .andExpect(header().string("X-jhipsterSampleApplicationApp-error", "error.insufficientfunds"));
    }

    @Test
    @WithMockUser(username = "admin", authorities = AuthoritiesConstants.ADMIN)
    void adminSeesAll() throws Exception {
        mockMvc
            .perform(get("/api/bank-accounts"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItems(accountA.getId().intValue(), accountB.getId().intValue())));
        mockMvc.perform(get("/api/bank-accounts/{id}", accountB.getId())).andExpect(status().isOk());
        mockMvc
            .perform(get("/api/operations?sort=id,desc&size=1000"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItems(operationA.getId().intValue(), operationB.getId().intValue())));
        mockMvc.perform(get("/api/operations/{id}", operationB.getId())).andExpect(status().isOk());
    }
}
