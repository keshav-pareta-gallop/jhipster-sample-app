package io.github.jhipster.sample.service;

import static io.github.jhipster.sample.domain.enumeration.Frequency.DAILY;
import static io.github.jhipster.sample.domain.enumeration.Frequency.MONTHLY;
import static io.github.jhipster.sample.domain.enumeration.Frequency.WEEKLY;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RecurrenceDatesTest {

    private static LocalDate d(String iso) {
        return LocalDate.parse(iso);
    }

    @Test
    void dailyAndWeeklyAdvanceByOneDayAndSevenDays() {
        assertThat(RecurrenceDates.next(d("2026-12-31"), DAILY, d("2026-12-31"))).isEqualTo(d("2027-01-01"));
        assertThat(RecurrenceDates.next(d("2026-02-26"), WEEKLY, d("2026-02-26"))).isEqualTo(d("2026-03-05"));
        assertThat(RecurrenceDates.occurrence(d("2026-01-01"), WEEKLY, 3)).isEqualTo(d("2026-01-22"));
    }

    @Test
    void monthlyIsAnchoredOnStartDayAndClampedToMonthEnd() {
        LocalDate start = d("2026-01-31");
        List<LocalDate> dates = new ArrayList<>();
        LocalDate current = start;
        for (int i = 0; i < 4; i++) {
            dates.add(current);
            current = RecurrenceDates.next(start, MONTHLY, current);
        }
        assertThat(dates).containsExactly(d("2026-01-31"), d("2026-02-28"), d("2026-03-31"), d("2026-04-30"));
    }

    @Test
    void monthlyOnLeapYears() {
        LocalDate start = d("2024-01-30");
        assertThat(RecurrenceDates.occurrence(start, MONTHLY, 1)).isEqualTo(d("2024-02-29"));
        assertThat(RecurrenceDates.occurrence(start, MONTHLY, 2)).isEqualTo(d("2024-03-30"));
        assertThat(RecurrenceDates.occurrence(d("2024-02-29"), MONTHLY, 12)).isEqualTo(d("2025-02-28"));
        assertThat(RecurrenceDates.occurrence(d("2024-02-29"), MONTHLY, 13)).isEqualTo(d("2025-03-29"));
        assertThat(RecurrenceDates.next(d("2028-01-31"), MONTHLY, d("2028-01-31"))).isEqualTo(d("2028-02-29"));
    }

    @Test
    void monthlyDayBelow29IsNeverClamped() {
        assertThat(RecurrenceDates.occurrence(d("2026-01-15"), MONTHLY, 13)).isEqualTo(d("2027-02-15"));
    }

    @Test
    void firstOnOrAfter() {
        // before the start: the start itself
        assertThat(RecurrenceDates.firstOnOrAfter(d("2026-05-10"), WEEKLY, d("2026-01-01"))).isEqualTo(d("2026-05-10"));
        // on an occurrence: that occurrence
        assertThat(RecurrenceDates.firstOnOrAfter(d("2026-01-01"), WEEKLY, d("2026-01-15"))).isEqualTo(d("2026-01-15"));
        // between occurrences: the following one
        assertThat(RecurrenceDates.firstOnOrAfter(d("2026-01-01"), WEEKLY, d("2026-01-16"))).isEqualTo(d("2026-01-22"));
        assertThat(RecurrenceDates.firstOnOrAfter(d("2026-01-01"), DAILY, d("2026-03-03"))).isEqualTo(d("2026-03-03"));
        // monthly with clamping: Feb 28 is the February occurrence of a 31st schedule
        assertThat(RecurrenceDates.firstOnOrAfter(d("2026-01-31"), MONTHLY, d("2026-02-15"))).isEqualTo(d("2026-02-28"));
        assertThat(RecurrenceDates.firstOnOrAfter(d("2026-01-31"), MONTHLY, d("2026-03-01"))).isEqualTo(d("2026-03-31"));
        assertThat(RecurrenceDates.firstOnOrAfter(d("2026-01-15"), MONTHLY, d("2026-03-16"))).isEqualTo(d("2026-04-15"));
    }
}
