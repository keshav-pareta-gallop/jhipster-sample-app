package io.github.jhipster.sample.domain;

import java.math.BigDecimal;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

public class BudgetTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static Budget getBudgetSample1() {
        return new Budget().id(1L).month("2026-11").limitAmount(new BigDecimal("100.00"));
    }

    public static Budget getBudgetSample2() {
        return new Budget().id(2L).month("2026-12").limitAmount(new BigDecimal("250.00"));
    }

    public static Budget getBudgetRandomSampleGenerator() {
        return new Budget()
            .id(longCount.incrementAndGet())
            .month("%04d-%02d".formatted(2000 + random.nextInt(100), 1 + random.nextInt(12)))
            .limitAmount(BigDecimal.valueOf(1 + random.nextInt(100_000), 2));
    }
}
