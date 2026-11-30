package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BudgetUsageCalculator}.
 */
class BudgetUsageCalculatorTest {

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    @Test
    void zeroSpentLeavesTheWholeLimit() {
        BudgetUsageCalculator.Result result = BudgetUsageCalculator.compute(bd("100.00"), BigDecimal.ZERO);

        assertThat(result.spent()).isEqualByComparingTo("0");
        assertThat(result.remaining()).isEqualByComparingTo("100.00");
        assertThat(result.percentUsed()).isEqualByComparingTo("0");
        assertThat(result.percentUsed().scale()).isEqualTo(2);
    }

    @Test
    void noOperationsMeansNullSpentCountsAsZero() {
        BudgetUsageCalculator.Result result = BudgetUsageCalculator.compute(bd("250"), null);

        assertThat(result.spent()).isEqualByComparingTo("0");
        assertThat(result.remaining()).isEqualByComparingTo("250");
        assertThat(result.percentUsed()).isEqualByComparingTo("0.00");
    }

    @Test
    void eightyPercentBoundary() {
        BudgetUsageCalculator.Result result = BudgetUsageCalculator.compute(bd("100.00"), bd("80.00"));

        assertThat(result.spent()).isEqualByComparingTo("80");
        assertThat(result.remaining()).isEqualByComparingTo("20");
        assertThat(result.percentUsed()).isEqualByComparingTo("80.00");
    }

    @Test
    void justBelowEightyPercent() {
        BudgetUsageCalculator.Result result = BudgetUsageCalculator.compute(bd("100.00"), bd("79.99"));

        assertThat(result.percentUsed()).isEqualByComparingTo("79.99");
        assertThat(result.remaining()).isEqualByComparingTo("20.01");
    }

    @Test
    void exactlyOneHundredPercent() {
        BudgetUsageCalculator.Result result = BudgetUsageCalculator.compute(bd("150.00"), bd("150.00"));

        assertThat(result.remaining()).isEqualByComparingTo("0");
        assertThat(result.percentUsed()).isEqualByComparingTo("100.00");
    }

    @Test
    void overOneHundredPercentIsNotCappedAndRemainingGoesNegative() {
        BudgetUsageCalculator.Result result = BudgetUsageCalculator.compute(bd("100"), bd("112"));

        assertThat(result.spent()).isEqualByComparingTo("112");
        assertThat(result.remaining()).isEqualByComparingTo("-12");
        assertThat(result.percentUsed()).isEqualByComparingTo("112.00");
    }

    @Test
    void percentIsRoundedHalfUpToTwoDecimals() {
        // 1 / 3 * 100 = 33.333... -> 33.33
        assertThat(BudgetUsageCalculator.compute(bd("3"), bd("1")).percentUsed()).isEqualTo(bd("33.33"));
        // 2 / 3 * 100 = 66.666... -> 66.67
        assertThat(BudgetUsageCalculator.compute(bd("3"), bd("2")).percentUsed()).isEqualTo(bd("66.67"));
        // 0.125 / 1000 * 100 = 0.0125 -> 0.01
        assertThat(BudgetUsageCalculator.compute(bd("1000"), bd("0.125")).percentUsed()).isEqualTo(bd("0.01"));
        // exact half: 0.005 % -> 0.01 (HALF_UP, not HALF_EVEN)
        assertThat(BudgetUsageCalculator.compute(bd("1000"), bd("0.05")).percentUsed()).isEqualTo(bd("0.01"));
        // 0.015 % -> 0.02 (HALF_UP)
        assertThat(BudgetUsageCalculator.compute(bd("1000"), bd("0.15")).percentUsed()).isEqualTo(bd("0.02"));
    }

    @Test
    void negativeSpentReducesUsage() {
        // refunds are not filtered: the raw sum is used
        BudgetUsageCalculator.Result result = BudgetUsageCalculator.compute(bd("100"), bd("-10"));

        assertThat(result.remaining()).isEqualByComparingTo("110");
        assertThat(result.percentUsed()).isEqualByComparingTo("-10.00");
    }

    @Test
    void zeroLimitIsRejected() {
        assertThatThrownBy(() -> BudgetUsageCalculator.compute(BigDecimal.ZERO, bd("10"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void negativeLimitIsRejected() {
        assertThatThrownBy(() -> BudgetUsageCalculator.compute(bd("-1"), bd("10"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void nullLimitIsRejected() {
        assertThatThrownBy(() -> BudgetUsageCalculator.compute(null, bd("10"))).isInstanceOf(IllegalArgumentException.class);
    }
}
