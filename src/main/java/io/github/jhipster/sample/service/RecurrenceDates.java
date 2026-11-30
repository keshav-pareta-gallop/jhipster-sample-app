package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.enumeration.Frequency;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

/**
 * Pure date maths of recurring operations.
 * <p>
 * Occurrence {@code n} (0-based) of a schedule starting on {@code start}:
 * <ul>
 *     <li>DAILY: {@code start + n days}</li>
 *     <li>WEEKLY: {@code start + 7n days}</li>
 *     <li>MONTHLY: same day-of-month as {@code start}, {@code n} months later, clamped to the month's last day
 *     (anchored on the start day, so Jan 31 → Feb 28/29 → Mar 31).</li>
 * </ul>
 */
public final class RecurrenceDates {

    private RecurrenceDates() {}

    /** The {@code index}-th (0-based) occurrence of the schedule. */
    public static LocalDate occurrence(LocalDate start, Frequency frequency, long index) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(frequency, "frequency");
        return switch (frequency) {
            case DAILY -> start.plusDays(index);
            case WEEKLY -> start.plusWeeks(index);
            case MONTHLY -> {
                YearMonth month = YearMonth.from(start).plusMonths(index);
                yield month.atDay(Math.min(start.getDayOfMonth(), month.lengthOfMonth()));
            }
        };
    }

    /**
     * The occurrence following {@code current} (which is expected to be an occurrence of the schedule; for any
     * other date this is the first occurrence strictly after it).
     */
    public static LocalDate next(LocalDate start, Frequency frequency, LocalDate current) {
        return firstOnOrAfter(start, frequency, current.plusDays(1));
    }

    /** The first occurrence on or after {@code date} (the start date when {@code date} is before it). */
    public static LocalDate firstOnOrAfter(LocalDate start, Frequency frequency, LocalDate date) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(frequency, "frequency");
        if (!date.isAfter(start)) {
            return start;
        }
        long index = switch (frequency) {
            case DAILY -> ChronoUnit.DAYS.between(start, date);
            case WEEKLY -> ceilDiv(ChronoUnit.DAYS.between(start, date), 7);
            case MONTHLY -> ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(date));
        };
        LocalDate candidate = occurrence(start, frequency, index);
        while (candidate.isBefore(date)) {
            candidate = occurrence(start, frequency, ++index);
        }
        return candidate;
    }

    private static long ceilDiv(long a, long b) {
        return Math.floorDiv(a + b - 1, b);
    }
}
