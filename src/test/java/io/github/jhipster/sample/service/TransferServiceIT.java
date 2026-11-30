package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.service.dto.TransferRequest;
import io.github.jhipster.sample.service.dto.TransferResult;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Integration tests for {@link TransferService}. Not {@code @Transactional}: every transfer commits or rolls back for
 * real, and balances and operations are read back from the database before and after.
 */
@IntegrationTest
class TransferServiceIT {

    private static final String OWNER_A = "transfer-owner-a";
    private static final String OWNER_B = "transfer-owner-b";
    private static final Instant NOW = Instant.parse("2026-11-30T09:15:00Z");
    private static final Instant FROM = Instant.parse("1970-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("3000-01-01T00:00:00Z");

    @Autowired
    private TransferService transferService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @MockitoSpyBean
    private OperationPostingService operationPostingService;

    @MockitoBean
    private Clock clock;

    private final List<BankAccount> accounts = new ArrayList<>();
    private final List<User> users = new ArrayList<>();

    private BankAccount mainA;
    private BankAccount savingsA;
    private BankAccount mainB;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW);
        User userA = createUser(OWNER_A);
        User userB = createUser(OWNER_B);
        mainA = createAccount("Main", "50.00", "100.00", userA);
        savingsA = createAccount("Savings", "1000.00", "0", userA);
        mainB = createAccount("B main", "500.00", "0", userB);
    }

    @AfterEach
    void cleanUp() {
        accounts.forEach(account -> operationRepository.deleteAll(operationsOf(account)));
        bankAccountRepository.deleteAll(accounts);
        userRepository.deleteAll(users);
        accounts.clear();
        users.clear();
    }

    private User createUser(String login) {
        User user = new User();
        user.setLogin(login);
        user.setPassword(RandomStringUtils.insecure().nextAlphanumeric(60));
        user.setActivated(true);
        user.setEmail(login + "@example.com");
        user.setLangKey("en");
        User saved = userRepository.saveAndFlush(user);
        users.add(saved);
        return saved;
    }

    private BankAccount createAccount(String name, String balance, String overdraftLimit, User owner) {
        BankAccount saved = bankAccountRepository.saveAndFlush(
            new BankAccount().name(name).balance(new BigDecimal(balance)).overdraftLimit(new BigDecimal(overdraftLimit)).user(owner)
        );
        accounts.add(saved);
        return saved;
    }

    private List<Operation> operationsOf(BankAccount account) {
        return operationRepository.findAllByBankAccountIdAndDateRange(account.getId(), FROM, TO);
    }

    private BigDecimal balanceOf(BankAccount account) {
        return bankAccountRepository.findById(account.getId()).orElseThrow().getBalance();
    }

    private void assertUnchanged(BankAccount... unchanged) {
        for (BankAccount account : unchanged) {
            assertThat(balanceOf(account)).as("balance of %s", account.getName()).isEqualByComparingTo(account.getBalance());
            assertThat(operationsOf(account)).as("operations of %s", account.getName()).isEmpty();
        }
    }

    private static TransferRequest request(BankAccount from, BankAccount to, String amount, String description) {
        return new TransferRequest(from.getId(), to.getId(), new BigDecimal(amount), description);
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void successfulTransferPostsPairedDebitAndCreditAndMovesBothBalances() {
        TransferResult result = transferService.transfer(request(mainA, savingsA, "30.00", null));

        assertThat(result.transferRef()).hasSize(36);
        assertThat(result.fromBalance()).isEqualByComparingTo("20.00");
        assertThat(result.toBalance()).isEqualByComparingTo("1030.00");
        assertThat(balanceOf(mainA)).isEqualByComparingTo("20.00");
        assertThat(balanceOf(savingsA)).isEqualByComparingTo("1030.00");

        List<Operation> debits = operationsOf(mainA);
        List<Operation> credits = operationsOf(savingsA);
        assertThat(debits)
            .singleElement()
            .satisfies(debit -> {
                assertThat(debit.getAmount()).isEqualByComparingTo("-30.00");
                assertThat(debit.getTransferRef()).isEqualTo(result.transferRef());
                assertThat(debit.getDate()).isEqualTo(NOW);
                assertThat(debit.getDescription()).isEqualTo("Transfer to Savings");
            });
        assertThat(credits)
            .singleElement()
            .satisfies(credit -> {
                assertThat(credit.getAmount()).isEqualByComparingTo("30.00");
                assertThat(credit.getTransferRef()).isEqualTo(result.transferRef());
                assertThat(credit.getDescription()).isEqualTo("Transfer from Main");
            });
        assertThat(operationRepository.findByTransferRef(result.transferRef())).hasSize(2);
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void transferUsesTheGivenDescriptionOnBothLegs() {
        TransferResult result = transferService.transfer(request(savingsA, mainA, "10.00", "Monthly saving"));

        assertThat(result.debit().getDescription()).isEqualTo("Monthly saving");
        assertThat(result.credit().getDescription()).isEqualTo("Monthly saving");
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void transferMayUseTheOverdraftLimit() {
        // balance 50 with an overdraft limit of 100: 150 is available
        transferService.transfer(request(mainA, savingsA, "150.00", null));

        assertThat(balanceOf(mainA)).isEqualByComparingTo("-100.00");
        assertThat(balanceOf(savingsA)).isEqualByComparingTo("1150.00");
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void insufficientFundsLeavesBothAccountsUnchanged() {
        assertThatThrownBy(() -> transferService.transfer(request(mainA, savingsA, "150.01", null))).isInstanceOfSatisfying(
            BusinessRuleException.class,
            e -> {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getErrorKey()).isEqualTo("insufficientfunds");
            }
        );

        assertUnchanged(mainA, savingsA);
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void failureOfTheCreditLegRollsBackTheDebit() {
        AtomicInteger calls = new AtomicInteger();
        doAnswer(invocation -> {
            if (calls.incrementAndGet() == 2) {
                throw new IllegalStateException("credit leg failed");
            }
            return invocation.callRealMethod();
        })
            .when(operationPostingService)
            .post(any(Operation.class));

        assertThatThrownBy(() -> transferService.transfer(request(mainA, savingsA, "30.00", null))).isInstanceOf(
            IllegalStateException.class
        );

        assertThat(calls).hasValue(2);
        assertUnchanged(mainA, savingsA);
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void sameAccountIsRejected() {
        assertThatThrownBy(() -> transferService.transfer(request(mainA, mainA, "1.00", null))).isInstanceOfSatisfying(
            BusinessRuleException.class,
            e -> {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getErrorKey()).isEqualTo("sameaccount");
            }
        );

        assertUnchanged(mainA);
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void anotherUsersAccountAsSourceOrTargetIsNotFound() {
        assertThatThrownBy(() -> transferService.transfer(request(mainB, mainA, "1.00", null))).isInstanceOfSatisfying(
            BusinessRuleException.class,
            e -> {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                assertThat(e.getErrorKey()).isEqualTo("accountnotfound");
            }
        );
        assertThatThrownBy(() -> transferService.transfer(request(mainA, mainB, "1.00", null))).isInstanceOfSatisfying(
            BusinessRuleException.class,
            e -> assertThat(e.getErrorKey()).isEqualTo("accountnotfound")
        );

        assertUnchanged(mainA, mainB);
    }

    @Test
    @WithMockUser(username = OWNER_A)
    void missingAccountIsNotFound() {
        assertThatThrownBy(() ->
            transferService.transfer(new TransferRequest(mainA.getId(), Long.MAX_VALUE, BigDecimal.ONE, null))
        ).isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.getErrorKey()).isEqualTo("accountnotfound"));

        assertUnchanged(mainA);
    }

    @Test
    @WithMockUser(username = "admin", authorities = "ROLE_ADMIN")
    void adminCannotTransferBetweenAccountsOfDifferentOwners() {
        assertThatThrownBy(() -> transferService.transfer(request(savingsA, mainB, "1.00", null))).isInstanceOfSatisfying(
            BusinessRuleException.class,
            e -> {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
                assertThat(e.getErrorKey()).isEqualTo("accountnotfound");
            }
        );

        assertUnchanged(savingsA, mainB);
    }

    @Test
    @WithMockUser(username = "admin", authorities = "ROLE_ADMIN")
    void adminCanTransferBetweenAccountsOfTheSameOwner() {
        transferService.transfer(request(savingsA, mainA, "5.00", null));

        assertThat(balanceOf(savingsA)).isEqualByComparingTo("995.00");
        assertThat(balanceOf(mainA)).isEqualByComparingTo("55.00");
    }
}
