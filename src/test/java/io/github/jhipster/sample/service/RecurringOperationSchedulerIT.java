package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.domain.enumeration.Frequency;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.RecurringOperationRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Integration tests for {@link RecurringOperationScheduler}: exactly once, catch-up, end date, overdraft retry.
 * <p>
 * Not {@code @Transactional}: the scheduler commits every occurrence in its own {@code REQUIRES_NEW} transaction,
 * so the data is committed here and removed in {@link #cleanUp()}. "Today" is pinned by calling
 * {@link RecurringOperationScheduler#runDue(LocalDate)} with a fixed date.
 */
@IntegrationTest
class RecurringOperationSchedulerIT {

    @Autowired
    private RecurringOperationScheduler scheduler;

    @Autowired
    private RecurringOperationRepository recurringOperationRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private Clock clock;

    private final List<Long> accountIds = new ArrayList<>();
    private final List<Long> recurringIds = new ArrayList<>();
    private final List<Long> labelIds = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        for (Long accountId : accountIds) {
            operationRepository.deleteAll(operations(accountId));
        }
        recurringOperationRepository.deleteAllById(recurringIds);
        bankAccountRepository.deleteAllById(accountIds);
        labelRepository.deleteAllById(labelIds);
    }

    private static LocalDate d(String iso) {
        return LocalDate.parse(iso);
    }

    private BankAccount account(String balance, String overdraftLimit) {
        BankAccount account = bankAccountRepository.saveAndFlush(
            new BankAccount().name("scheduler-it").balance(new BigDecimal(balance)).overdraftLimit(new BigDecimal(overdraftLimit))
        );
        accountIds.add(account.getId());
        return account;
    }

    private RecurringOperation schedule(BankAccount account, String amount, Frequency frequency, String start, String end) {
        return schedule(account, amount, frequency, start, end, Set.of());
    }

    private RecurringOperation schedule(
        BankAccount account,
        String amount,
        Frequency frequency,
        String start,
        String end,
        Set<Label> labels
    ) {
        RecurringOperation ro = recurringOperationRepository.saveAndFlush(
            new RecurringOperation()
                .bankAccount(account)
                .amount(new BigDecimal(amount))
                .description("scheduled " + frequency)
                .frequency(frequency)
                .startDate(d(start))
                .endDate(end == null ? null : d(end))
                .nextRunDate(d(start))
                .active(true)
                .labels(new java.util.HashSet<>(labels))
        );
        recurringIds.add(ro.getId());
        return ro;
    }

    private List<Operation> operations(Long accountId) {
        return operationRepository.findByBankAccountIdAndDateRange(accountId, Instant.EPOCH, Instant.parse("9999-01-01T00:00:00Z"));
    }

    private List<LocalDate> occurrences(BankAccount account) {
        return operations(account.getId()).stream().map(Operation::getOccurrenceDate).toList();
    }

    private BigDecimal balance(BankAccount account) {
        return bankAccountRepository.findById(account.getId()).orElseThrow().getBalance();
    }

    private RecurringOperation reload(RecurringOperation ro) {
        return recurringOperationRepository.findById(ro.getId()).orElseThrow();
    }

    @Test
    void catchUpPostsEveryMissedPeriodInDateOrder() {
        BankAccount account = account("1000.00", "0");
        RecurringOperation ro = schedule(account, "-100.00", Frequency.MONTHLY, "2026-01-31", null);

        RecurringOperationScheduler.RunResult result = scheduler.runDue(d("2026-04-15"));

        assertThat(result.posted()).isEqualTo(3);
        List<Operation> ops = operations(account.getId());
        assertThat(ops).extracting(Operation::getOccurrenceDate).containsExactly(d("2026-01-31"), d("2026-02-28"), d("2026-03-31"));
        assertThat(ops)
            .extracting(Operation::getDate)
            .containsExactly(
                d("2026-01-31").atStartOfDay(clock.getZone()).toInstant(),
                d("2026-02-28").atStartOfDay(clock.getZone()).toInstant(),
                d("2026-03-31").atStartOfDay(clock.getZone()).toInstant()
            );
        assertThat(ops).allSatisfy(op -> {
            assertThat(op.getRecurringOperation().getId()).isEqualTo(ro.getId());
            assertThat(op.getAmount()).isEqualByComparingTo("-100.00");
            assertThat(op.getDescription()).isEqualTo("scheduled MONTHLY");
        });
        assertThat(balance(account)).isEqualByComparingTo("700.00");
        RecurringOperation after = reload(ro);
        assertThat(after.getNextRunDate()).isEqualTo(d("2026-04-30"));
        assertThat(after.getActive()).isTrue();
    }

    @Test
    void runningTwiceTheSameDayPostsEachPeriodExactlyOnce() {
        BankAccount account = account("0.00", "0");
        RecurringOperation ro = schedule(account, "10.00", Frequency.DAILY, "2026-03-01", null);

        assertThat(scheduler.runDue(d("2026-03-03")).posted()).isEqualTo(3);
        assertThat(scheduler.runDue(d("2026-03-03")).posted()).isZero();

        assertThat(occurrences(account)).containsExactly(d("2026-03-01"), d("2026-03-02"), d("2026-03-03"));
        assertThat(balance(account)).isEqualByComparingTo("30.00");
        assertThat(reload(ro).getNextRunDate()).isEqualTo(d("2026-03-04"));

        // next day: only the new period
        assertThat(scheduler.runDue(d("2026-03-04")).posted()).isEqualTo(1);
        assertThat(balance(account)).isEqualByComparingTo("40.00");
    }

    @Test
    void databaseRejectsASecondOperationForTheSameOccurrence() {
        BankAccount account = account("0.00", "0");
        RecurringOperation ro = schedule(account, "10.00", Frequency.DAILY, "2026-03-01", null);
        scheduler.runDue(d("2026-03-01"));

        Operation duplicate = new Operation()
            .date(Instant.parse("2026-03-01T00:00:00Z"))
            .description("duplicate")
            .amount(BigDecimal.TEN)
            .bankAccount(account)
            .recurringOperation(ro)
            .occurrenceDate(d("2026-03-01"));
        assertThatThrownBy(() -> operationRepository.saveAndFlush(duplicate)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(occurrences(account)).containsExactly(d("2026-03-01"));
    }

    @Test
    void occurrenceAlreadyPostedElsewhereIsSkippedNotDoublePosted() {
        BankAccount account = account("0.00", "0");
        RecurringOperation ro = schedule(account, "10.00", Frequency.DAILY, "2026-03-01", null);
        // Simulates another node that posted 03-01 but whose nextRunDate update was lost.
        operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.parse("2026-03-01T00:00:00Z"))
                .description("posted elsewhere")
                .amount(BigDecimal.TEN)
                .bankAccount(account)
                .recurringOperation(ro)
                .occurrenceDate(d("2026-03-01"))
        );

        RecurringOperationScheduler.RunResult result = scheduler.runDue(d("2026-03-02"));

        assertThat(result.posted()).isEqualTo(1);
        assertThat(occurrences(account)).containsExactly(d("2026-03-01"), d("2026-03-02"));
        // only the newly posted one moved the balance (the direct insert above did not)
        assertThat(balance(account)).isEqualByComparingTo("10.00");
        assertThat(reload(ro).getNextRunDate()).isEqualTo(d("2026-03-03"));
    }

    @Test
    void endDateIsInclusiveThenScheduleIsDeactivated() {
        BankAccount account = account("100.00", "0");
        RecurringOperation ro = schedule(account, "-5.00", Frequency.WEEKLY, "2026-03-02", "2026-03-16");

        scheduler.runDue(d("2026-04-30"));

        assertThat(occurrences(account)).containsExactly(d("2026-03-02"), d("2026-03-09"), d("2026-03-16"));
        RecurringOperation after = reload(ro);
        assertThat(after.getActive()).isFalse();
        assertThat(after.getNextRunDate()).isEqualTo(d("2026-03-23"));
        assertThat(balance(account)).isEqualByComparingTo("85.00");

        assertThat(scheduler.runDue(d("2026-06-30")).posted()).isZero();
        assertThat(occurrences(account)).hasSize(3);
    }

    @Test
    void endDateOnTheLastOccurrenceDeactivatesOnceReached() {
        BankAccount account = account("0.00", "0");
        RecurringOperation ro = schedule(account, "1.00", Frequency.DAILY, "2026-03-01", "2026-03-02");

        scheduler.runDue(d("2026-03-01"));
        assertThat(reload(ro).getActive()).isTrue();
        scheduler.runDue(d("2026-03-02"));
        assertThat(reload(ro).getActive()).isFalse();
        assertThat(occurrences(account)).containsExactly(d("2026-03-01"), d("2026-03-02"));
    }

    @Test
    void overdraftBreachIsNotPostedAndRetriedOnTheNextRun() {
        BankAccount account = account("50.00", "0");
        RecurringOperation ro = schedule(account, "-30.00", Frequency.MONTHLY, "2026-01-10", null);

        RecurringOperationScheduler.RunResult first = scheduler.runDue(d("2026-03-15"));

        // January fits (50 -> 20), February would go to -10: not posted, nextRunDate stays on it
        assertThat(first.posted()).isEqualTo(1);
        assertThat(first.failedSchedules()).isEqualTo(1);
        assertThat(occurrences(account)).containsExactly(d("2026-01-10"));
        assertThat(balance(account)).isEqualByComparingTo("20.00");
        assertThat(reload(ro).getNextRunDate()).isEqualTo(d("2026-02-10"));
        assertThat(reload(ro).getActive()).isTrue();

        // a credit arrives; the next run posts the retried February and March
        BankAccount funded = bankAccountRepository.findById(account.getId()).orElseThrow();
        funded.setBalance(new BigDecimal("100.00"));
        bankAccountRepository.saveAndFlush(funded);

        RecurringOperationScheduler.RunResult second = scheduler.runDue(d("2026-03-15"));
        assertThat(second.posted()).isEqualTo(2);
        assertThat(occurrences(account)).containsExactly(d("2026-01-10"), d("2026-02-10"), d("2026-03-10"));
        assertThat(balance(account)).isEqualByComparingTo("40.00");
        assertThat(reload(ro).getNextRunDate()).isEqualTo(d("2026-04-10"));
    }

    @Test
    void oneFailingScheduleDoesNotBlockOthers() {
        BankAccount broke = account("0.00", "0");
        BankAccount funded = account("0.00", "0");
        RecurringOperation failing = schedule(broke, "-10.00", Frequency.DAILY, "2026-03-01", null);
        schedule(funded, "25.00", Frequency.DAILY, "2026-03-01", null);

        RecurringOperationScheduler.RunResult result = scheduler.runDue(d("2026-03-02"));

        assertThat(result.posted()).isEqualTo(2);
        assertThat(result.failedSchedules()).isEqualTo(1);
        assertThat(occurrences(broke)).isEmpty();
        assertThat(balance(broke)).isEqualByComparingTo("0.00");
        assertThat(reload(failing).getNextRunDate()).isEqualTo(d("2026-03-01"));
        assertThat(occurrences(funded)).containsExactly(d("2026-03-01"), d("2026-03-02"));
        assertThat(balance(funded)).isEqualByComparingTo("50.00");
    }

    @Test
    void overdraftLimitAllowsScheduledDebitsBelowZero() {
        BankAccount account = account("0.00", "50.00");
        schedule(account, "-20.00", Frequency.WEEKLY, "2026-03-02", null);

        scheduler.runDue(d("2026-03-31"));

        // -20, -40 fit within the 50 limit; -60 does not
        assertThat(occurrences(account)).containsExactly(d("2026-03-02"), d("2026-03-09"));
        assertThat(balance(account)).isEqualByComparingTo("-40.00");
    }

    @Test
    void inactiveAndFutureSchedulesAreNotPosted() {
        BankAccount account = account("0.00", "0");
        RecurringOperation inactive = schedule(account, "10.00", Frequency.DAILY, "2026-03-01", null);
        inactive.setActive(false);
        recurringOperationRepository.saveAndFlush(inactive);
        schedule(account, "10.00", Frequency.DAILY, "2026-04-01", null);

        assertThat(scheduler.runDue(d("2026-03-31")).posted()).isZero();
        assertThat(occurrences(account)).isEmpty();
    }

    @Test
    void labelsAreCopiedOntoGeneratedOperations() {
        Label label = labelRepository.saveAndFlush(new Label().label("scheduler-it-label"));
        labelIds.add(label.getId());
        BankAccount account = account("0.00", "0");
        schedule(account, "10.00", Frequency.DAILY, "2026-03-01", null, Set.of(label));

        scheduler.runDue(d("2026-03-01"));

        List<Operation> ops = operations(account.getId());
        assertThat(ops).hasSize(1);
        assertThat(ops.get(0).getLabels()).extracting(Label::getId).containsExactly(label.getId());
    }
}
