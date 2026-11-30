package io.github.jhipster.sample.service;

import static io.github.jhipster.sample.service.RecurringOperationPeriodPoster.nextPeriod;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.github.jhipster.sample.domain.enumeration.Frequency;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the period arithmetic of recurring operations and for the scheduler's use of the {@link Clock}.
 */
class RecurringOperationServiceTest {

    @Test
    void dailyAndWeeklyAddOneDayAndOneWeek() {
        LocalDate start = LocalDate.of(2026, 11, 25);

        assertThat(nextPeriod(Frequency.DAILY, start, LocalDate.of(2026, 11, 30))).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(nextPeriod(Frequency.WEEKLY, start, LocalDate.of(2026, 12, 30))).isEqualTo(LocalDate.of(2027, 1, 6));
    }

    @Test
    void monthlyIsAnchoredToTheStartDayOfMonth() {
        LocalDate start = LocalDate.of(2026, 1, 31);

        LocalDate february = nextPeriod(Frequency.MONTHLY, start, start);
        LocalDate march = nextPeriod(Frequency.MONTHLY, start, february);
        LocalDate april = nextPeriod(Frequency.MONTHLY, start, march);

        assertThat(february).isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(march).isEqualTo(LocalDate.of(2026, 3, 31));
        assertThat(april).isEqualTo(LocalDate.of(2026, 4, 30));
        assertThat(nextPeriod(Frequency.MONTHLY, start, april)).isEqualTo(LocalDate.of(2026, 5, 31));
    }

    @Test
    void monthlyHandlesLeapYearsAndYearBoundaries() {
        LocalDate start = LocalDate.of(2024, 1, 31);

        assertThat(nextPeriod(Frequency.MONTHLY, start, start)).isEqualTo(LocalDate.of(2024, 2, 29));
        assertThat(nextPeriod(Frequency.MONTHLY, start, LocalDate.of(2024, 2, 29))).isEqualTo(LocalDate.of(2024, 3, 31));
        assertThat(nextPeriod(Frequency.MONTHLY, LocalDate.of(2025, 12, 15), LocalDate.of(2025, 12, 15))).isEqualTo(
            LocalDate.of(2026, 1, 15)
        );
    }

    @Test
    void schedulerRunsForTodayOfTheInjectedClock() {
        RecurringOperationService service = mock(RecurringOperationService.class);
        Clock fixed = Clock.fixed(Instant.parse("2026-11-30T00:05:00Z"), ZoneOffset.UTC);

        new RecurringOperationScheduler(service, fixed).postDueRecurringOperations();

        verify(service).runDue(LocalDate.of(2026, 11, 30));
    }
}
