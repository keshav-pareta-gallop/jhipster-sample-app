package io.github.jhipster.sample.domain;

import static io.github.jhipster.sample.domain.BudgetTestSamples.*;
import static io.github.jhipster.sample.domain.LabelTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.jhipster.sample.web.rest.TestUtil;
import java.util.regex.Pattern;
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
        user.setLogin("owner");

        budget.setUser(user);
        assertThat(budget.getUser()).isEqualTo(user);

        budget.user(null);
        assertThat(budget.getUser()).isNull();
    }

    @Test
    void monthRegexAcceptsOnlyYearDashMonth() {
        Pattern monthPattern = Pattern.compile(Budget.MONTH_REGEX);
        assertThat(monthPattern.matcher("2026-01").matches()).isTrue();
        assertThat(monthPattern.matcher("2026-11").matches()).isTrue();
        assertThat(monthPattern.matcher("2026-12").matches()).isTrue();
        assertThat(monthPattern.matcher("2026-13").matches()).isFalse();
        assertThat(monthPattern.matcher("2026-00").matches()).isFalse();
        assertThat(monthPattern.matcher("2026/11").matches()).isFalse();
        assertThat(monthPattern.matcher("2026-1").matches()).isFalse();
        assertThat(monthPattern.matcher("26-11").matches()).isFalse();
    }

    @Test
    void randomSamplesHaveValidMonth() {
        Pattern monthPattern = Pattern.compile(Budget.MONTH_REGEX);
        for (int i = 0; i < 50; i++) {
            assertThat(getBudgetRandomSampleGenerator().getMonth()).matches(monthPattern);
        }
    }
}
