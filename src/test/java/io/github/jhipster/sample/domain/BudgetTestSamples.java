package io.github.jhipster.sample.domain;

import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

public class BudgetTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static Budget getBudgetSample1() {
        return new Budget().id(1L).month("2026-01");
    }

    public static Budget getBudgetSample2() {
        return new Budget().id(2L).month("2026-02");
    }

    public static Budget getBudgetRandomSampleGenerator() {
        return new Budget().id(longCount.incrementAndGet()).month("2026-%02d".formatted(random.nextInt(12) + 1));
    }
}
