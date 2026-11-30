package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.service.dto.LabelTotalDTO;
import io.github.jhipster.sample.service.dto.StatementDTO;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for the statement maths of {@link StatementService}.
 */
class StatementServiceTest {

    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    private final Label groceries = new Label().id(1L).label("groceries");
    private final Label housing = new Label().id(2L).label("housing");
    private final Label shared = new Label().id(3L).label("shared");

    private final BankAccount account = new BankAccount().id(7L).name("Main").balance(new BigDecimal("1240.50"));

    private static Operation operation(long id, String date, String amount, Label... labels) {
        return new Operation()
            .id(id)
            .date(Instant.parse(date))
            .description("op " + id)
            .amount(new BigDecimal(amount))
            .labels(new java.util.HashSet<>(Set.of(labels)));
    }

    @Test
    void closingRemovesLaterOperationsAndOpeningRemovesTheMonth() {
        List<Operation> month = List.of(
            operation(1, "2026-11-01T00:00:00Z", "-950.00", housing),
            operation(2, "2026-11-28T00:00:00Z", "3200.00"),
            operation(3, "2026-11-30T23:59:59Z", "-84.20", groceries)
        );

        // 100.00 was posted in December, after the month
        StatementDTO statement = StatementService.compute(account, NOVEMBER, month, new BigDecimal("100.00"));

        assertThat(statement.month()).isEqualTo("2026-11");
        assertThat(statement.account().id()).isEqualTo(7L);
        assertThat(statement.account().name()).isEqualTo("Main");
        assertThat(statement.closingBalance()).isEqualByComparingTo("1140.50");
        assertThat(statement.totalCredits()).isEqualByComparingTo("3200.00");
        assertThat(statement.totalDebits()).isEqualByComparingTo("-1034.20");
        // opening = closing - (credits + debits) = 1140.50 - 2165.80
        assertThat(statement.openingBalance()).isEqualByComparingTo("-1025.30");
        assertThat(statement.openingBalance().scale()).isEqualTo(2);
    }

    @Test
    void operationsAreSortedByDate() {
        List<Operation> month = List.of(
            operation(3, "2026-11-20T00:00:00Z", "-1.00"),
            operation(1, "2026-11-02T00:00:00Z", "-1.00"),
            operation(2, "2026-11-02T00:00:00Z", "-1.00")
        );

        StatementDTO statement = StatementService.compute(account, NOVEMBER, month, BigDecimal.ZERO);

        assertThat(statement.operations()).extracting(Operation::getId).containsExactly(1L, 2L, 3L);
    }

    @Test
    void operationWithSeveralLabelsCountsTowardEachAndUnlabelledIsGrouped() {
        List<Operation> month = List.of(
            operation(1, "2026-11-03T00:00:00Z", "-84.20", groceries, shared),
            operation(2, "2026-11-29T00:00:00Z", "-239.80", groceries),
            operation(3, "2026-11-10T00:00:00Z", "-2000.00"),
            operation(4, "2026-11-11T00:00:00Z", "15.00", shared),
            operation(5, "2026-11-12T00:00:00Z", "5.00")
        );

        List<LabelTotalDTO> totals = StatementService.compute(account, NOVEMBER, month, BigDecimal.ZERO).labelTotals();

        assertThat(totals).extracting(LabelTotalDTO::label).containsExactly("groceries", "shared", "Unlabelled");
        assertThat(totals.get(0)).satisfies(t -> {
            assertThat(t.labelId()).isEqualTo(1L);
            assertThat(t.count()).isEqualTo(2);
            assertThat(t.credits()).isEqualByComparingTo("0.00");
            assertThat(t.debits()).isEqualByComparingTo("-324.00");
            assertThat(t.net()).isEqualByComparingTo("-324.00");
        });
        assertThat(totals.get(1)).satisfies(t -> {
            assertThat(t.count()).isEqualTo(2);
            assertThat(t.credits()).isEqualByComparingTo("15.00");
            assertThat(t.debits()).isEqualByComparingTo("-84.20");
            assertThat(t.net()).isEqualByComparingTo("-69.20");
        });
        assertThat(totals.get(2)).satisfies(t -> {
            assertThat(t.labelId()).isNull();
            assertThat(t.count()).isEqualTo(2);
            assertThat(t.credits()).isEqualByComparingTo("5.00");
            assertThat(t.debits()).isEqualByComparingTo("-2000.00");
        });
    }

    @Test
    void futureMonthIsEmptyWithOpeningEqualToClosing() {
        StatementDTO statement = StatementService.compute(account, YearMonth.of(2099, 1), List.of(), BigDecimal.ZERO);

        assertThat(statement.operations()).isEmpty();
        assertThat(statement.labelTotals()).isEmpty();
        assertThat(statement.totalCredits()).isEqualByComparingTo("0.00");
        assertThat(statement.totalDebits()).isEqualByComparingTo("0.00");
        assertThat(statement.openingBalance()).isEqualByComparingTo(statement.closingBalance()).isEqualByComparingTo("1240.50");
    }

    @Test
    void amountsAreRoundedHalfEvenToTwoDecimals() {
        BankAccount odd = new BankAccount().id(8L).name("Odd").balance(new BigDecimal("10.125"));

        StatementDTO statement = StatementService.compute(odd, NOVEMBER, List.of(), BigDecimal.ZERO);

        assertThat(statement.closingBalance()).isEqualTo(new BigDecimal("10.12"));
    }

    @Test
    void monthIsValidated() {
        StatementService service = new StatementService(null, null, Clock.fixed(Instant.parse("2026-11-30T12:00:00Z"), ZoneOffset.UTC));

        assertThat(service.parseMonth("2026-02")).isEqualTo(YearMonth.of(2026, 2));
        assertThat(service.parseMonth(null)).isEqualTo(NOVEMBER);
        assertThat(service.parseMonth("")).isEqualTo(NOVEMBER);
        for (String invalid : new String[] { "2026-13", "2026-00", "2026-1", "26-11", "2026/11", "november" }) {
            assertThatThrownBy(() -> service.parseMonth(invalid))
                .as(invalid)
                .isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.getErrorKey()).isEqualTo("invalidmonth"));
        }
    }

    @Test
    void monthStartsAtMidnightUtc() {
        assertThat(StatementService.startOf(NOVEMBER)).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));
        assertThat(StatementService.startOf(NOVEMBER.plusMonths(1))).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
    }
}
