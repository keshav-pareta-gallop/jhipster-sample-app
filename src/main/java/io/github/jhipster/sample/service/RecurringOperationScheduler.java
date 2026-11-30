package io.github.jhipster.sample.service;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Posts due recurring operations once a day (cron {@code application.recurring.cron}, default 00:05). Missed runs
 * (downtime) are caught up by the next run because every period up to today is posted.
 */
@Component
public class RecurringOperationScheduler {

    private final RecurringOperationService recurringOperationService;

    private final Clock clock;

    public RecurringOperationScheduler(RecurringOperationService recurringOperationService, Clock clock) {
        this.recurringOperationService = recurringOperationService;
        this.clock = clock;
    }

    @Scheduled(cron = "${application.recurring.cron:0 5 0 * * *}")
    public void postDueRecurringOperations() {
        recurringOperationService.runDue(LocalDate.now(clock));
    }
}
