package io.github.jhipster.sample.domain;

import static io.github.jhipster.sample.domain.BankAccountTestSamples.*;
import static io.github.jhipster.sample.domain.LabelTestSamples.*;
import static io.github.jhipster.sample.domain.RecurringOperationTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.jhipster.sample.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RecurringOperationTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(RecurringOperation.class);
        RecurringOperation recurringOperation1 = getRecurringOperationSample1();
        RecurringOperation recurringOperation2 = new RecurringOperation();
        assertThat(recurringOperation1).isNotEqualTo(recurringOperation2);

        recurringOperation2.setId(recurringOperation1.getId());
        assertThat(recurringOperation1).isEqualTo(recurringOperation2);

        recurringOperation2 = getRecurringOperationSample2();
        assertThat(recurringOperation1).isNotEqualTo(recurringOperation2);
    }

    @Test
    void bankAccountTest() {
        RecurringOperation recurringOperation = getRecurringOperationRandomSampleGenerator();
        BankAccount bankAccountBack = getBankAccountRandomSampleGenerator();

        recurringOperation.setBankAccount(bankAccountBack);
        assertThat(recurringOperation.getBankAccount()).isEqualTo(bankAccountBack);

        recurringOperation.bankAccount(null);
        assertThat(recurringOperation.getBankAccount()).isNull();
    }

    @Test
    void labelTest() {
        RecurringOperation recurringOperation = getRecurringOperationRandomSampleGenerator();
        Label labelBack = getLabelRandomSampleGenerator();

        recurringOperation.addLabel(labelBack);
        assertThat(recurringOperation.getLabels()).containsOnly(labelBack);

        recurringOperation.removeLabel(labelBack);
        assertThat(recurringOperation.getLabels()).doesNotContain(labelBack);

        recurringOperation.labels(new HashSet<>(Set.of(labelBack)));
        assertThat(recurringOperation.getLabels()).containsOnly(labelBack);

        recurringOperation.setLabels(new HashSet<>());
        assertThat(recurringOperation.getLabels()).doesNotContain(labelBack);
    }
}
