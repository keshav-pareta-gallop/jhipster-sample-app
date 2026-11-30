package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link OperationPostingService}: the single write path and its overdraft rule.
 */
@IntegrationTest
@Transactional
class OperationPostingServiceIT {

    private static final Instant DATE = Instant.parse("2026-11-15T10:00:00Z");

    @Autowired
    private OperationPostingService operationPostingService;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private EntityManager em;

    private BankAccount main;

    @BeforeEach
    void setUp() {
        main = bankAccountRepository.saveAndFlush(
            new BankAccount().name("Main").balance(new BigDecimal("100.00")).overdraftLimit(new BigDecimal("100.00"))
        );
    }

    private Operation operation(BankAccount account, String amount) {
        return new Operation().date(DATE).description("Groceries").amount(new BigDecimal(amount)).bankAccount(account);
    }

    private BigDecimal persistedBalance(BankAccount account) {
        em.flush();
        em.clear();
        return bankAccountRepository.findById(account.getId()).orElseThrow().getBalance();
    }

    @Test
    void debitWithinOverdraftLimitIsPostedAndUpdatesBalance() {
        Operation saved = operationPostingService.post(operation(main, "-150.00"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getImportHash()).hasSize(64);
        assertThat(persistedBalance(main)).isEqualByComparingTo("-50.00");
    }

    @Test
    void debitDownToExactlyTheLimitIsAccepted() {
        operationPostingService.post(operation(main, "-200.00"));

        assertThat(persistedBalance(main)).isEqualByComparingTo("-100.00");
    }

    @Test
    void debitBreachingOverdraftLimitIsRejectedAndBalanceUnchanged() {
        long operationsBefore = operationRepository.count();

        assertThatThrownBy(() -> operationPostingService.post(operation(main, "-220.00"))).isInstanceOfSatisfying(
            BusinessRuleException.class,
            e -> {
                assertThat(e.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(e.getErrorKey()).isEqualTo("insufficientfunds");
                assertThat(e.getEntityName()).isEqualTo("operation");
                assertThat(e.getBody().getDetail()).isEqualTo(
                    "Operation would take balance of 'Main' to -120.00, below the overdraft limit of -100.00."
                );
                assertThat(e.getBody().getProperties()).containsEntry("message", "error.insufficientfunds");
            }
        );

        assertThat(operationRepository.count()).isEqualTo(operationsBefore);
        assertThat(persistedBalance(main)).isEqualByComparingTo("100.00");
    }

    @Test
    void creditOnOverdrawnAccountIsAccepted() {
        BankAccount overdrawn = bankAccountRepository.saveAndFlush(
            new BankAccount().name("Overdrawn").balance(new BigDecimal("-500.00")).overdraftLimit(BigDecimal.ZERO)
        );

        operationPostingService.post(operation(overdrawn, "10.00"));

        assertThat(persistedBalance(overdrawn)).isEqualByComparingTo("-490.00");
    }

    @Test
    void updateReChecksTheLimitAgainstTheBalanceAfterTheChange() {
        Operation saved = operationPostingService.post(operation(main, "-50.00"));
        assertThat(persistedBalance(main)).isEqualByComparingTo("50.00");
        Operation existing = operationRepository.findById(saved.getId()).orElseThrow();

        // -50 -> -140: balance 50 + 50 - 140 = -40, within the -100 limit
        Operation updated = operationPostingService.update(existing, operation(existing.getBankAccount(), "-140.00"));
        assertThat(updated.getAmount()).isEqualByComparingTo("-140.00");
        assertThat(persistedBalance(main)).isEqualByComparingTo("-40.00");

        // -140 -> -250: balance -40 + 140 - 250 = -150, below the limit
        Operation reloaded = operationRepository.findById(saved.getId()).orElseThrow();
        assertThatThrownBy(() ->
            operationPostingService.update(reloaded, operation(reloaded.getBankAccount(), "-250.00"))
        ).isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.getErrorKey()).isEqualTo("insufficientfunds"));
        assertThat(persistedBalance(main)).isEqualByComparingTo("-40.00");
        assertThat(operationRepository.findById(saved.getId()).orElseThrow().getAmount()).isEqualByComparingTo("-140.00");
    }

    @Test
    void updateMovingToAnotherAccountReversesOnOldAndAppliesOnNew() {
        BankAccount savings = bankAccountRepository.saveAndFlush(
            new BankAccount().name("Savings").balance(new BigDecimal("1000.00")).overdraftLimit(BigDecimal.ZERO)
        );
        Operation saved = operationPostingService.post(operation(main, "-30.00"));
        Operation existing = operationRepository.findById(saved.getId()).orElseThrow();

        operationPostingService.update(existing, operation(savings, "-30.00"));

        assertThat(persistedBalance(main)).isEqualByComparingTo("100.00");
        assertThat(persistedBalance(savings)).isEqualByComparingTo("970.00");
    }

    @Test
    void updateKeepsServerManagedFields() {
        Operation saved = operationPostingService.post(operation(main, "-10.00").transferRef("6f1c2d55-1111-4444-8888-000000000001"));
        Operation existing = operationRepository.findById(saved.getId()).orElseThrow();

        operationPostingService.update(existing, operation(existing.getBankAccount(), "-12.00"));

        em.flush();
        em.clear();
        assertThat(operationRepository.findById(saved.getId()).orElseThrow().getTransferRef()).isEqualTo(
            "6f1c2d55-1111-4444-8888-000000000001"
        );
    }

    @Test
    void deleteReversesTheAmount() {
        Operation saved = operationPostingService.post(operation(main, "-60.00"));
        assertThat(persistedBalance(main)).isEqualByComparingTo("40.00");

        operationPostingService.delete(operationRepository.findById(saved.getId()).orElseThrow());

        assertThat(persistedBalance(main)).isEqualByComparingTo("100.00");
        assertThat(operationRepository.findById(saved.getId())).isEmpty();
    }

    @Test
    void operationWithoutAccountSkipsBalanceLogic() {
        Operation saved = operationPostingService.post(operation(null, "-1000000.00"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getImportHash()).isNull();
    }

    @Test
    void importHashUsesUtcDayAmountScaleAndNormalisedDescription() {
        String hash = OperationPostingService.importHash(7L, Instant.parse("2026-11-15T23:30:00Z"), new BigDecimal("-12.5"), "  Rent ");

        assertThat(hash)
            .hasSize(64)
            .isEqualTo(OperationPostingService.importHash(7L, Instant.parse("2026-11-15T00:00:00Z"), new BigDecimal("-12.50"), "rent"))
            .isNotEqualTo(OperationPostingService.importHash(7L, Instant.parse("2026-11-16T00:00:00Z"), new BigDecimal("-12.50"), "rent"));
    }
}
