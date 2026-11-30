package io.github.jhipster.sample.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class RecurringOperationTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static RecurringOperation getRecurringOperationSample1() {
        return new RecurringOperation().id(1L).description("description1");
    }

    public static RecurringOperation getRecurringOperationSample2() {
        return new RecurringOperation().id(2L).description("description2");
    }

    public static RecurringOperation getRecurringOperationRandomSampleGenerator() {
        return new RecurringOperation().id(longCount.incrementAndGet()).description(UUID.randomUUID().toString());
    }
}
