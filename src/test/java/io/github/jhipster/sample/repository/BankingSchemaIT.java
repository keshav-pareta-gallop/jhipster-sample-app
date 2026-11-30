package io.github.jhipster.sample.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.domain.enumeration.Frequency;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

/**
 * Checks the banking schema (Liquibase changelogs) and the new repository queries.
 */
@IntegrationTest
@Transactional
class BankingSchemaIT {

    @Autowired
    private EntityManager em;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private RecurringOperationRepository recurringOperationRepository;

    @Autowired
    private LabelRepository labelRepository;

    private BankAccount newAccount() {
        BankAccount account = new BankAccount().name("schema-it").balance(new BigDecimal("100.00"));
        return bankAccountRepository.saveAndFlush(account);
    }

    private RecurringOperation newRecurring(BankAccount account, LocalDate start) {
        RecurringOperation ro = new RecurringOperation()
            .bankAccount(account)
            .amount(new BigDecimal("-10.00"))
            .description("rent")
            .frequency(Frequency.MONTHLY)
            .startDate(start);
        return recurringOperationRepository.saveAndFlush(ro);
    }

    @Test
    void overdraftLimitDefaultsToZero() {
        BankAccount account = newAccount();
        em.clear();
        assertThat(bankAccountRepository.findByIdForUpdate(account.getId()))
            .get()
            .satisfies(a -> assertThat(a.getOverdraftLimit()).isEqualByComparingTo(BigDecimal.ZERO));
    }

    @Test
    void recurringOperationDefaultsAndLabels() {
        BankAccount account = newAccount();
        Label label = labelRepository.saveAndFlush(new Label().label("rent-label"));
        RecurringOperation ro = newRecurring(account, LocalDate.of(2026, 1, 31));
        ro.addLabel(label);
        recurringOperationRepository.saveAndFlush(ro);
        em.clear();

        RecurringOperation loaded = recurringOperationRepository.findOneWithEagerRelationships(ro.getId()).orElseThrow();
        assertThat(loaded.getActive()).isTrue();
        assertThat(loaded.getNextRunDate()).isEqualTo(LocalDate.of(2026, 1, 31));
        assertThat(loaded.getVersion()).isNotNull();
        assertThat(loaded.getLabels()).extracting(Label::getId).containsExactly(label.getId());
        assertThat(loaded.getBankAccount().getId()).isEqualTo(account.getId());

        assertThat(recurringOperationRepository.findDueIds(LocalDate.of(2026, 1, 30))).doesNotContain(ro.getId());
        assertThat(recurringOperationRepository.findDueIds(LocalDate.of(2026, 1, 31))).contains(ro.getId());
        assertThat(recurringOperationRepository.findDue(LocalDate.of(2026, 2, 1)))
            .extracting(RecurringOperation::getId)
            .contains(ro.getId());
    }

    @Test
    void occurrenceIsUniquePerRecurringOperation() {
        BankAccount account = newAccount();
        RecurringOperation ro = newRecurring(account, LocalDate.of(2026, 1, 1));
        LocalDate occurrence = LocalDate.of(2026, 1, 1);
        operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.parse("2026-01-01T00:00:00Z"))
                .amount(new BigDecimal("-10.00"))
                .bankAccount(account)
                .recurringOperation(ro)
                .occurrenceDate(occurrence)
        );
        assertThat(operationRepository.existsByRecurringOperationIdAndOccurrenceDate(ro.getId(), occurrence)).isTrue();

        Operation duplicate = new Operation()
            .date(Instant.parse("2026-01-01T00:00:00Z"))
            .amount(new BigDecimal("-10.00"))
            .bankAccount(account)
            .recurringOperation(ro)
            .occurrenceDate(occurrence);
        assertThatThrownBy(() -> operationRepository.saveAndFlush(duplicate)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void manualOperationsWithNullOccurrenceDoNotCollide() {
        BankAccount account = newAccount();
        Instant date = Instant.parse("2026-03-10T10:00:00Z");
        operationRepository.saveAndFlush(
            new Operation().date(date).amount(new BigDecimal("5.00")).description("Coffee").bankAccount(account)
        );
        operationRepository.saveAndFlush(
            new Operation().date(date).amount(new BigDecimal("5.00")).description("coffee ").bankAccount(account).transferRef("ref-1")
        );

        Instant from = Instant.parse("2026-03-01T00:00:00Z");
        Instant to = Instant.parse("2026-04-01T00:00:00Z");
        assertThat(operationRepository.findByBankAccountIdAndDateRange(account.getId(), from, to)).hasSize(2);
        assertThat(operationRepository.sumAmountByBankAccountIdSince(account.getId(), from)).isEqualByComparingTo("10.00");
        assertThat(operationRepository.sumAmountByBankAccountIdSince(account.getId(), to)).isEqualByComparingTo("0");
        assertThat(
            operationRepository.findDuplicateCandidates(
                account.getId(),
                Instant.parse("2026-03-10T00:00:00Z"),
                Instant.parse("2026-03-11T00:00:00Z"),
                new BigDecimal("5.00")
            )
        ).hasSize(2);
        List<Operation> byRef = operationRepository.findByTransferRef("ref-1");
        assertThat(byRef).hasSize(1);
    }
}
