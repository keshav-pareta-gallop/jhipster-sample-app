package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.domain.enumeration.Frequency;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.RecurringOperationRepository;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Posts one period of a recurring operation and advances its {@code nextRunDate}, both in one {@code REQUIRES_NEW}
 * transaction: a failure (e.g. insufficient funds) rolls back only that period, never earlier periods or other schedules.
 */
@Service
public class RecurringOperationPeriodPoster {

    private static final Logger LOG = LoggerFactory.getLogger(RecurringOperationPeriodPoster.class);

    private final RecurringOperationRepository recurringOperationRepository;

    private final OperationRepository operationRepository;

    private final OperationPostingService operationPostingService;

    public RecurringOperationPeriodPoster(
        RecurringOperationRepository recurringOperationRepository,
        OperationRepository operationRepository,
        OperationPostingService operationPostingService
    ) {
        this.recurringOperationRepository = recurringOperationRepository;
        this.operationRepository = operationRepository;
        this.operationPostingService = operationPostingService;
    }

    /**
     * Posts the period {@code nextRunDate} of the schedule if it is due ({@code <= today}) and within the end date.
     * A period that already has an operation is not posted again (exactly once), only skipped.
     *
     * @param recurringOperationId the schedule.
     * @param today the run date.
     * @return true if a period was handled and the next one may be due too; false when nothing is due any more.
     * @throws BusinessRuleException {@code insufficientfunds} if the posting breaches the overdraft limit (nothing changes).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public boolean postNextPeriod(Long recurringOperationId, LocalDate today) {
        RecurringOperation schedule = recurringOperationRepository.findOneWithEagerRelationships(recurringOperationId).orElse(null);
        if (schedule == null || !Boolean.TRUE.equals(schedule.getActive())) {
            return false;
        }
        LocalDate period = schedule.getNextRunDate();
        if (period.isAfter(today)) {
            return false;
        }
        if (isAfterEnd(schedule, period)) {
            schedule.setActive(false);
            return false;
        }

        if (operationRepository.existsByRecurringOperationIdAndPeriodDate(recurringOperationId, period)) {
            LOG.debug("Period {} of recurring operation {} already posted, skipping", period, recurringOperationId);
        } else {
            operationPostingService.post(
                new Operation()
                    .date(period.atStartOfDay(ZoneOffset.UTC).toInstant())
                    .description(schedule.getDescription())
                    .amount(schedule.getAmount())
                    .bankAccount(schedule.getBankAccount())
                    .labels(new HashSet<>(schedule.getLabels()))
                    .recurringOperation(schedule)
                    .periodDate(period)
            );
            LOG.debug("Posted period {} of recurring operation {}", period, recurringOperationId);
        }

        LocalDate next = nextPeriod(schedule.getFrequency(), schedule.getStartDate(), period);
        schedule.setNextRunDate(next);
        if (isAfterEnd(schedule, next)) {
            schedule.setActive(false);
        }
        return schedule.getActive();
    }

    /**
     * The period after {@code period}. DAILY adds a day and WEEKLY a week. MONTHLY stays anchored to the start date's
     * day of month ({@code startDate.plusMonths(n)}), so Jan 31 is followed by Feb 28 (or 29) and then Mar 31.
     */
    public static LocalDate nextPeriod(Frequency frequency, LocalDate startDate, LocalDate period) {
        return switch (frequency) {
            case DAILY -> period.plusDays(1);
            case WEEKLY -> period.plusWeeks(1);
            case MONTHLY -> startDate.plusMonths(ChronoUnit.MONTHS.between(YearMonth.from(startDate), YearMonth.from(period)) + 1);
        };
    }

    private static boolean isAfterEnd(RecurringOperation schedule, LocalDate date) {
        return schedule.getEndDate() != null && date.isAfter(schedule.getEndDate());
    }
}
