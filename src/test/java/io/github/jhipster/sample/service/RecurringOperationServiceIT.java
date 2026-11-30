package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Integration tests for {@link RecurringOperationService#runDue(LocalDate)}: exactly once, catch-up, end date, month-end
 * anchoring and overdraft handling. Not {@code @Transactional}: every period is posted in its own transaction, which
 * must see the committed test data.
 */
@IntegrationTest
class RecurringOperationServiceIT {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);
    private static final Instant FROM = Instant.parse("1970-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("3000-01-01T00:00:00Z");

    @Autowired
    private RecurringOperationService recurringOperationService;

    @Autowired
    private RecurringOperationRepository recurringOperationRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private LabelRepository labelRepository;

    private final List<BankAccount> accounts = new ArrayList<>();
    private final List<RecurringOperation> schedules = new ArrayList<>();

    private BankAccount account;
    private Label label;

    @BeforeEach
    void setUp() {
        account = createAccount("1000.00", "0");
        label = labelRepository.saveAndFlush(new Label().label("recurring-it"));
    }

    @AfterEach
    void cleanUp() {
        accounts.forEach(a -> operationRepository.deleteAll(operationRepository.findAllByBankAccountIdAndDateRange(a.getId(), FROM, TO)));
        recurringOperationRepository.deleteAll(schedules);
        bankAccountRepository.deleteAll(accounts);
        labelRepository.delete(label);
        accounts.clear();
        schedules.clear();
    }

    private BankAccount createAccount(String balance, String overdraftLimit) {
        BankAccount saved = bankAccountRepository.saveAndFlush(
            new BankAccount().name("Recurring IT").balance(new BigDecimal(balance)).overdraftLimit(new BigDecimal(overdraftLimit))
        );
        accounts.add(saved);
        return saved;
    }

    private RecurringOperation schedule(BankAccount on, String amount, Frequency frequency, LocalDate start, LocalDate end) {
        RecurringOperation saved = recurringOperationRepository.saveAndFlush(
            new RecurringOperation()
                .amount(new BigDecimal(amount))
                .description("Rent")
                .frequency(frequency)
                .startDate(start)
                .endDate(end)
                .nextRunDate(start)
                .active(true)
                .bankAccount(on)
                .labels(new java.util.HashSet<>(Set.of(label)))
        );
        schedules.add(saved);
        return saved;
    }

    private List<Operation> operationsOf(BankAccount on) {
        return operationRepository.findAllWithLabelsByBankAccountIdAndDateRange(on.getId(), FROM, TO);
    }

    private List<LocalDate> periodsOf(BankAccount on) {
        return operationsOf(on).stream().map(Operation::getPeriodDate).toList();
    }

    private RecurringOperation reload(RecurringOperation schedule) {
        return recurringOperationRepository.findById(schedule.getId()).orElseThrow();
    }

    private BigDecimal balanceOf(BankAccount on) {
        return bankAccountRepository.findById(on.getId()).orElseThrow().getBalance();
    }

    @Test
    void dailyCatchUpPostsEveryMissedPeriodExactlyOnce() {
        RecurringOperation daily = schedule(account, "-10.00", Frequency.DAILY, TODAY.minusDays(5), null);

        recurringOperationService.runDue(TODAY);
        recurringOperationService.runDue(TODAY);

        assertThat(periodsOf(account)).containsExactly(
            TODAY.minusDays(5),
            TODAY.minusDays(4),
            TODAY.minusDays(3),
            TODAY.minusDays(2),
            TODAY.minusDays(1),
            TODAY
        );
        assertThat(reload(daily).getNextRunDate()).isEqualTo(TODAY.plusDays(1));
        assertThat(reload(daily).getActive()).isTrue();
    }

    @Test
    void secondRunOnTheNextDayPostsOnlyTheNewPeriod() {
        schedule(account, "-10.00", Frequency.DAILY, TODAY.minusDays(1), null);

        recurringOperationService.runDue(TODAY);
        recurringOperationService.runDue(TODAY.plusDays(1));

        assertThat(periodsOf(account)).containsExactly(TODAY.minusDays(1), TODAY, TODAY.plusDays(1));
    }

    @Test
    void generatedOperationsReferenceTheirScheduleAndUpdateTheBalance() {
        RecurringOperation daily = schedule(account, "-10.00", Frequency.DAILY, TODAY.minusDays(2), null);

        recurringOperationService.runDue(TODAY);

        List<Operation> operations = operationsOf(account);
        assertThat(operations)
            .hasSize(3)
            .allSatisfy(operation -> {
                assertThat(operation.getRecurringOperation().getId()).isEqualTo(daily.getId());
                assertThat(operation.getAmount()).isEqualByComparingTo("-10.00");
                assertThat(operation.getDescription()).isEqualTo("Rent");
                assertThat(operation.getLabels()).extracting(Label::getId).containsExactly(label.getId());
                assertThat(operation.getDate()).isEqualTo(operation.getPeriodDate().atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
            });
        assertThat(operationRepository.countByRecurringOperationId(daily.getId())).isEqualTo(3);
        assertThat(balanceOf(account)).isEqualByComparingTo("970.00");
    }

    @Test
    void weeklyCatchUp() {
        RecurringOperation weekly = schedule(account, "-39.90", Frequency.WEEKLY, TODAY.minusWeeks(3), null);

        recurringOperationService.runDue(TODAY);

        assertThat(periodsOf(account)).containsExactly(TODAY.minusWeeks(3), TODAY.minusWeeks(2), TODAY.minusWeeks(1), TODAY);
        assertThat(reload(weekly).getNextRunDate()).isEqualTo(TODAY.plusWeeks(1));
    }

    @Test
    void monthlyCatchUp() {
        RecurringOperation monthly = schedule(account, "3200.00", Frequency.MONTHLY, LocalDate.of(2026, 8, 28), null);

        recurringOperationService.runDue(TODAY);

        assertThat(periodsOf(account)).containsExactly(
            LocalDate.of(2026, 8, 28),
            LocalDate.of(2026, 9, 28),
            LocalDate.of(2026, 10, 28),
            LocalDate.of(2026, 11, 28)
        );
        assertThat(reload(monthly).getNextRunDate()).isEqualTo(LocalDate.of(2026, 12, 28));
        assertThat(balanceOf(account)).isEqualByComparingTo("13800.00");
    }

    @Test
    void monthlyMonthEndIsAnchoredToTheStartDay() {
        RecurringOperation monthly = schedule(account, "-1.00", Frequency.MONTHLY, LocalDate.of(2024, 1, 31), null);

        recurringOperationService.runDue(LocalDate.of(2024, 4, 30));

        assertThat(periodsOf(account)).containsExactly(
            LocalDate.of(2024, 1, 31),
            LocalDate.of(2024, 2, 29),
            LocalDate.of(2024, 3, 31),
            LocalDate.of(2024, 4, 30)
        );
        assertThat(reload(monthly).getNextRunDate()).isEqualTo(LocalDate.of(2024, 5, 31));
    }

    @Test
    void nothingIsPostedAfterTheEndDateAndTheScheduleIsDeactivated() {
        RecurringOperation daily = schedule(account, "-10.00", Frequency.DAILY, TODAY.minusDays(5), TODAY.minusDays(3));

        recurringOperationService.runDue(TODAY);
        recurringOperationService.runDue(TODAY.plusDays(10));

        assertThat(periodsOf(account)).containsExactly(TODAY.minusDays(5), TODAY.minusDays(4), TODAY.minusDays(3));
        RecurringOperation reloaded = reload(daily);
        assertThat(reloaded.getActive()).isFalse();
        assertThat(reloaded.getNextRunDate()).isEqualTo(TODAY.minusDays(2));
    }

    @Test
    void futureScheduleIsNotPostedYet() {
        RecurringOperation future = schedule(account, "-10.00", Frequency.DAILY, TODAY.plusDays(1), null);

        recurringOperationService.runDue(TODAY);

        assertThat(operationsOf(account)).isEmpty();
        assertThat(reload(future).getNextRunDate()).isEqualTo(TODAY.plusDays(1));
    }

    @Test
    void inactiveScheduleIsIgnored() {
        RecurringOperation paused = schedule(account, "-10.00", Frequency.DAILY, TODAY.minusDays(2), null);
        paused.setActive(false);
        recurringOperationRepository.saveAndFlush(paused);

        recurringOperationService.runDue(TODAY);

        assertThat(operationsOf(account)).isEmpty();
    }

    @Test
    void alreadyPostedPeriodIsNotPostedTwice() {
        RecurringOperation daily = schedule(account, "-10.00", Frequency.DAILY, TODAY.minusDays(1), null);
        // a previous run posted the period but crashed before advancing nextRunDate
        operationRepository.saveAndFlush(
            new Operation()
                .date(TODAY.minusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant())
                .amount(new BigDecimal("-10.00"))
                .bankAccount(account)
                .recurringOperation(daily)
                .periodDate(TODAY.minusDays(1))
        );

        recurringOperationService.runDue(TODAY);

        assertThat(periodsOf(account)).containsExactly(TODAY.minusDays(1), TODAY);
        assertThat(reload(daily).getNextRunDate()).isEqualTo(TODAY.plusDays(1));
    }

    @Test
    void overdraftBreachSkipsThePeriodWithoutAdvancingAndRetriesNextRun() {
        BankAccount poor = createAccount("25.00", "0");
        RecurringOperation daily = schedule(poor, "-10.00", Frequency.DAILY, TODAY.minusDays(5), null);
        RecurringOperation other = schedule(account, "-1.00", Frequency.DAILY, TODAY, null);

        recurringOperationService.runDue(TODAY);

        // 25 -> 15 -> 5, the third period would take the balance to -5
        assertThat(periodsOf(poor)).containsExactly(TODAY.minusDays(5), TODAY.minusDays(4));
        assertThat(balanceOf(poor)).isEqualByComparingTo("5.00");
        assertThat(reload(daily).getNextRunDate()).isEqualTo(TODAY.minusDays(3));
        assertThat(reload(daily).getActive()).isTrue();
        // another schedule is not affected
        assertThat(periodsOf(account)).containsExactly(TODAY);
        assertThat(reload(other).getNextRunDate()).isEqualTo(TODAY.plusDays(1));

        // funds arrive: the next run catches up the remaining periods
        BankAccount funded = bankAccountRepository.findById(poor.getId()).orElseThrow();
        funded.setBalance(new BigDecimal("100.00"));
        bankAccountRepository.saveAndFlush(funded);
        recurringOperationService.runDue(TODAY);

        assertThat(periodsOf(poor)).hasSize(6);
        assertThat(balanceOf(poor)).isEqualByComparingTo("60.00");
        assertThat(reload(daily).getNextRunDate()).isEqualTo(TODAY.plusDays(1));
    }
}
