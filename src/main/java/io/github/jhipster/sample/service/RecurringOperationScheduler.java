package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.RecurringOperationRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Posts due {@link RecurringOperation}s as {@link Operation}s.
 * <p>
 * Runs daily (cron {@code application.recurring.cron}, default 00:05) and once when the application is ready, so a
 * restart catches up straight away. Every occurrence is posted in its own {@code REQUIRES_NEW} transaction: the
 * operation (stamped with its recurring operation and occurrence date) and the advanced {@code nextRunDate} commit
 * together. Missed periods are posted one after the other in date order (catch-up); the end date is inclusive and
 * the schedule is deactivated once it is passed.
 * <p>
 * Exactly once: an occurrence already present (unique {@code (recurring_operation_id, occurrence_date)}) is skipped,
 * a concurrent insert by another node fails on that constraint or on the recurring operation's {@code @Version} and is
 * rolled back. A debit that would breach the overdraft limit is not posted and {@code nextRunDate} stays put so it is
 * retried on the next run. One failing schedule never blocks the others.
 */
@Service
public class RecurringOperationScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(RecurringOperationScheduler.class);

    /** Safety net against a runaway loop (e.g. a daily schedule started decades ago). */
    private static final int MAX_OCCURRENCES_PER_RUN = 10_000;

    private final RecurringOperationRepository recurringOperationRepository;
    private final OperationRepository operationRepository;
    private final OperationPostingService postingService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final boolean runOnStartup;

    public RecurringOperationScheduler(
        RecurringOperationRepository recurringOperationRepository,
        OperationRepository operationRepository,
        OperationPostingService postingService,
        PlatformTransactionManager transactionManager,
        Clock clock,
        @Value("${application.recurring.run-on-startup:true}") boolean runOnStartup
    ) {
        this.recurringOperationRepository = recurringOperationRepository;
        this.operationRepository = operationRepository;
        this.postingService = postingService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
        this.runOnStartup = runOnStartup;
    }

    /** Result of one run. */
    public record RunResult(int posted, int failedSchedules) {}

    /** Outcome of one occurrence transaction. */
    private enum Step {
        POSTED,
        SKIPPED_ALREADY_POSTED,
        DONE,
    }

    @Scheduled(cron = "${application.recurring.cron:0 5 0 * * *}")
    public void scheduledRun() {
        runDue(LocalDate.now(clock));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUpOnStartup() {
        if (!runOnStartup) {
            return;
        }
        try {
            runDue(LocalDate.now(clock));
        } catch (RuntimeException e) {
            // e.g. Liquibase still migrating asynchronously (dev profile): the daily run will catch up.
            LOG.warn("Recurring operations catch-up on startup failed, it will happen on the next scheduled run: {}", e.toString());
        }
    }

    /**
     * Posts every occurrence due on or before {@code today}.
     */
    public RunResult runDue(LocalDate today) {
        List<Long> dueIds = recurringOperationRepository.findDueIds(today);
        LOG.debug("Recurring operations due on {}: {}", today, dueIds);
        int[] posted = { 0 };
        int failed = 0;
        for (Long id : dueIds) {
            try {
                processSchedule(id, today, posted);
            } catch (InsufficientFundsException e) {
                failed++;
                LOG.warn("Recurring operation {} not posted: {} It will be retried on the next run.", id, e.getMessage());
            } catch (DataIntegrityViolationException | ObjectOptimisticLockingFailureException e) {
                // Another run (e.g. another node) posted or changed it concurrently: never double-post.
                LOG.info("Recurring operation {} was processed concurrently, skipping: {}", id, e.getMessage());
            } catch (RuntimeException e) {
                failed++;
                LOG.error("Recurring operation {} could not be processed", id, e);
            }
        }
        if (posted[0] > 0 || failed > 0) {
            LOG.info("Recurring operations run for {}: {} operation(s) posted, {} schedule(s) failed", today, posted[0], failed);
        }
        return new RunResult(posted[0], failed);
    }

    /** Posts the due occurrences of one schedule, one transaction each, counting postings into {@code posted[0]}. */
    private void processSchedule(Long id, LocalDate today, int[] posted) {
        for (int i = 0; i < MAX_OCCURRENCES_PER_RUN; i++) {
            Step step = transactionTemplate.execute(status -> processNextOccurrence(id, today));
            if (step == Step.POSTED) {
                posted[0]++;
            } else if (step == Step.DONE) {
                return;
            }
        }
        LOG.warn("Recurring operation {} still has due occurrences after {} postings; continuing next run", id, MAX_OCCURRENCES_PER_RUN);
    }

    private Step processNextOccurrence(Long id, LocalDate today) {
        RecurringOperation ro = recurringOperationRepository.findOneWithEagerRelationships(id).orElse(null);
        if (ro == null || !Boolean.TRUE.equals(ro.getActive()) || ro.getNextRunDate() == null || ro.getNextRunDate().isAfter(today)) {
            return Step.DONE;
        }
        LocalDate occurrence = ro.getNextRunDate();
        if (ro.getEndDate() != null && occurrence.isAfter(ro.getEndDate())) {
            ro.setActive(false);
            recurringOperationRepository.saveAndFlush(ro);
            return Step.DONE;
        }

        Step step;
        if (operationRepository.existsByRecurringOperationIdAndOccurrenceDate(id, occurrence)) {
            LOG.debug("Occurrence {} of recurring operation {} already posted", occurrence, id);
            step = Step.SKIPPED_ALREADY_POSTED;
        } else {
            Operation operation = new Operation()
                .date(occurrence.atStartOfDay(clock.getZone()).toInstant())
                .description(ro.getDescription())
                .amount(ro.getAmount())
                .bankAccount(ro.getBankAccount())
                .labels(new HashSet<>(ro.getLabels()))
                .recurringOperation(ro)
                .occurrenceDate(occurrence);
            postingService.post(operation);
            // Surface a duplicate occurrence (unique constraint) inside this transaction.
            operationRepository.flush();
            step = Step.POSTED;
        }

        LocalDate next = RecurrenceDates.next(ro.getStartDate(), ro.getFrequency(), occurrence);
        ro.setNextRunDate(next);
        if (ro.getEndDate() != null && next.isAfter(ro.getEndDate())) {
            ro.setActive(false);
        }
        recurringOperationRepository.saveAndFlush(ro);
        return step;
    }
}
