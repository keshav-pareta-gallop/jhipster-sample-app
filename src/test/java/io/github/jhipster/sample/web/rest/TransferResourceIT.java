package io.github.jhipster.sample.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doCallRealMethod;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.service.OperationPostingService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for {@link TransferResource}: paired legs, atomicity, overdraft limits, ownership and validation.
 * <p>
 * Not {@code @Transactional}: the transfer must commit (or roll back) for real so atomicity is observable; created
 * rows are removed in {@link #cleanUp()}.
 */
@IntegrationTest
@AutoConfigureMockMvc
@WithMockUser(username = "user")
class TransferResourceIT {

    private static final String API = "/api/transfers";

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

    @MockitoSpyBean
    private OperationPostingService operationPostingService;

    private final List<Long> accountIds = new ArrayList<>();

    private User user;
    private User admin;
    private BankAccount from;
    private BankAccount to;
    private BankAccount others;

    @BeforeEach
    void setUp() {
        user = userRepository.findOneByLogin("user").orElseThrow();
        admin = userRepository.findOneByLogin("admin").orElseThrow();
        from = account("transfer-from", user, "100.00", "0");
        to = account("transfer-to", user, "10.00", "0");
        others = account("transfer-others", admin, "500.00", "0");
    }

    @AfterEach
    void cleanUp() {
        List<Operation> created = operationRepository
            .findAll()
            .stream()
            .filter(o -> o.getBankAccount() != null && accountIds.contains(o.getBankAccount().getId()))
            .toList();
        operationRepository.deleteAll(created);
        bankAccountRepository.deleteAllById(accountIds);
    }

    private BankAccount account(String name, User owner, String balance, String overdraft) {
        BankAccount account = bankAccountRepository.saveAndFlush(
            new BankAccount().name(name).user(owner).balance(new BigDecimal(balance)).overdraftLimit(new BigDecimal(overdraft))
        );
        accountIds.add(account.getId());
        return account;
    }

    private ResultActions transfer(Long fromId, Long toId, Object amount, String description) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("fromAccountId", fromId);
        body.put("toAccountId", toId);
        body.put("amount", amount);
        if (description != null) {
            body.put("description", description);
        }
        return mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body)));
    }

    private BigDecimal balance(BankAccount account) {
        return bankAccountRepository.findById(account.getId()).orElseThrow().getBalance();
    }

    private List<Operation> operations(BankAccount account) {
        return operationRepository
            .findAll()
            .stream()
            .filter(o -> o.getBankAccount() != null && account.getId().equals(o.getBankAccount().getId()))
            .toList();
    }

    private void assertNothingMoved(String fromBalance, String toBalance) {
        assertThat(balance(from)).isEqualByComparingTo(fromBalance);
        assertThat(balance(to)).isEqualByComparingTo(toBalance);
        assertThat(operations(from)).isEmpty();
        assertThat(operations(to)).isEmpty();
    }

    @Test
    void transferMovesMoneyAsPairedDebitAndCredit() throws Exception {
        MvcResult result = transfer(from.getId(), to.getId(), 30.5, null)
            .andExpect(status().isCreated())
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.transferRef").isString())
            .andExpect(jsonPath("$.fromBalance").value(69.5))
            .andExpect(jsonPath("$.toBalance").value(40.5))
            .andExpect(jsonPath("$.debitOperation.amount").value(-30.5))
            .andExpect(jsonPath("$.debitOperation.bankAccountId").value(from.getId()))
            .andExpect(jsonPath("$.debitOperation.description").value("Transfer to transfer-to"))
            .andExpect(jsonPath("$.creditOperation.amount").value(30.5))
            .andExpect(jsonPath("$.creditOperation.bankAccountId").value(to.getId()))
            .andExpect(jsonPath("$.creditOperation.description").value("Transfer from transfer-from"))
            .andReturn();
        JsonNode json = om.readTree(result.getResponse().getContentAsString());
        String ref = json.get("transferRef").asString();
        assertThat(json.get("debitOperation").get("transferRef").asString()).isEqualTo(ref);
        assertThat(json.get("creditOperation").get("transferRef").asString()).isEqualTo(ref);

        assertThat(balance(from)).isEqualByComparingTo("69.50");
        assertThat(balance(to)).isEqualByComparingTo("40.50");
        List<Operation> legs = operationRepository.findByTransferRef(ref);
        assertThat(legs).hasSize(2);
        assertThat(legs)
            .extracting(Operation::getAmount)
            .usingElementComparator(BigDecimal::compareTo)
            .containsExactlyInAnyOrder(new BigDecimal("-30.50"), new BigDecimal("30.50"));
    }

    @Test
    void transferUsesTheGivenDescriptionForBothLegs() throws Exception {
        transfer(from.getId(), to.getId(), "5", "Pocket money")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.debitOperation.description").value("Pocket money"))
            .andExpect(jsonPath("$.creditOperation.description").value("Pocket money"));
    }

    @Test
    void insufficientFundsRollsBackBothLegs() throws Exception {
        transfer(from.getId(), to.getId(), "100.01", null)
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.message").value("error.insufficientfunds"))
            .andExpect(jsonPath("$.available").value(100.0))
            .andExpect(
                jsonPath("$.detail").value(
                    "Insufficient funds: this operation would take the balance to -0.01, below the overdraft limit of 0.00."
                )
            );
        assertNothingMoved("100.00", "10.00");
    }

    @Test
    void failureOnTheCreditLegRollsBackTheDebit() throws Exception {
        doCallRealMethod()
            .doThrow(new IllegalStateException("simulated failure on the credit leg"))
            .when(operationPostingService)
            .post(any(Operation.class));

        transfer(from.getId(), to.getId(), "20", null).andExpect(status().is5xxServerError());

        assertNothingMoved("100.00", "10.00");
    }

    @Test
    void overdraftLimitAllowsGoingNegativeUpToTheLimit() throws Exception {
        BankAccount withOverdraft = account("transfer-overdraft", user, "50.00", "100.00");

        transfer(withOverdraft.getId(), to.getId(), "150.00", null)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.fromBalance").value(-100.0));
        assertThat(balance(withOverdraft)).isEqualByComparingTo("-100.00");

        transfer(withOverdraft.getId(), to.getId(), "0.01", null)
            .andExpect(status().is(422))
            .andExpect(jsonPath("$.message").value("error.insufficientfunds"));
        assertThat(balance(withOverdraft)).isEqualByComparingTo("-100.00");
        assertThat(balance(to)).isEqualByComparingTo("160.00");
    }

    @Test
    void sameAccountIsRejected() throws Exception {
        transfer(from.getId(), from.getId(), "10", null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.sameaccount"));
        assertNothingMoved("100.00", "10.00");
    }

    @Test
    void anotherUsersAccountIsNotFound() throws Exception {
        transfer(from.getId(), others.getId(), "10", null).andExpect(status().isNotFound());
        transfer(others.getId(), from.getId(), "10", null).andExpect(status().isNotFound());
        transfer(from.getId(), Long.MAX_VALUE, "10", null).andExpect(status().isNotFound());
        assertNothingMoved("100.00", "10.00");
        assertThat(balance(others)).isEqualByComparingTo("500.00");
    }

    @Test
    void invalidAmountsAreRejected() throws Exception {
        for (Object amount : new Object[] { "0", "-5", "1.234", null }) {
            transfer(from.getId(), to.getId(), amount, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("error.invalidamount"));
        }
        assertNothingMoved("100.00", "10.00");
    }

    @Test
    void missingAccountIdIsRejected() throws Exception {
        transfer(null, to.getId(), "10", null).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "admin", authorities = { AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER })
    void adminMayTransferBetweenAccountsOfTheSameUserOnly() throws Exception {
        transfer(from.getId(), others.getId(), "10", null)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.differentowners"));
        assertThat(balance(others)).isEqualByComparingTo("500.00");

        transfer(from.getId(), to.getId(), "10", null).andExpect(status().isCreated());
        assertThat(balance(from)).isEqualByComparingTo("90.00");
        assertThat(balance(to)).isEqualByComparingTo("20.00");
    }

    @Test
    @WithUnauthenticatedMockUser
    void unauthenticatedIsRejected() throws Exception {
        transfer(from.getId(), to.getId(), "10", null).andExpect(status().isUnauthorized());
    }
}
