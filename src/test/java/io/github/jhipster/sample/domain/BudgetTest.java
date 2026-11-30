package io.github.jhipster.sample.domain;

import static io.github.jhipster.sample.domain.BudgetTestSamples.*;
import static io.github.jhipster.sample.domain.LabelTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.jhipster.sample.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class BudgetTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(Budget.class);
        Budget budget1 = getBudgetSample1();
        Budget budget2 = new Budget();
        assertThat(budget1).isNotEqualTo(budget2);

        budget2.setId(budget1.getId());
        assertThat(budget1).isEqualTo(budget2);

        budget2 = getBudgetSample2();
        assertThat(budget1).isNotEqualTo(budget2);
    }

    @Test
    void labelTest() {
        Budget budget = getBudgetRandomSampleGenerator();
        Label labelBack = getLabelRandomSampleGenerator();

        budget.setLabel(labelBack);
        assertThat(budget.getLabel()).isEqualTo(labelBack);

        budget.label(null);
        assertThat(budget.getLabel()).isNull();
    }

    @Test
    void userTest() {
        Budget budget = getBudgetRandomSampleGenerator();
        User user = new User();
        user.setId(42L);

        budget.setUser(user);
        assertThat(budget.getUser()).isEqualTo(user);

        budget.user(null);
        assertThat(budget.getUser()).isNull();
    }
}
