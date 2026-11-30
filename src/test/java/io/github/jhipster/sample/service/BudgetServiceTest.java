package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.jhipster.sample.domain.Budget;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BudgetRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.service.dto.BudgetUsageDTO;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Unit tests for {@link BudgetService}: usage math, month boundaries, uniqueness and ownership.
 */
@ExtendWith(MockitoExtension.class)
class BudgetServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long LABEL_ID = 11L;

    @Mock
    private BudgetRepository budgetRepository;

    @Mock
    private UserRepository userRepository;

    private BudgetService budgetService;

    private User alice;

    private Label groceries;

    @BeforeEach
    void setUp() {
        budgetService = new BudgetService(budgetRepository, userRepository);
        alice = new User();
        alice.setId(USER_ID);
        alice.setLogin("alice");
        groceries = new Label().id(LABEL_ID).label("Groceries");
        authenticate("alice", AuthoritiesConstants.USER);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private static void authenticate(String login, String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(
                login,
                "password",
                List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList()
            )
        );
    }

    private Budget budget(String month, String limit) {
        return new Budget().id(1L).month(month).limitAmount(new BigDecimal(limit)).label(groceries).user(alice);
    }

    private void stubSpent(String spent) {
        when(budgetRepository.sumSpent(eq(USER_ID), eq(LABEL_ID), any(Instant.class), any(Instant.class))).thenReturn(
            spent == null ? null : new BigDecimal(spent)
        );
    }

    @Test
    void usageWithNothingSpent() {
        stubSpent("0");

        BudgetUsageDTO usage = budgetService.computeUsage(budget("2026-11", "100.00"));

        assertThat(usage.budgetId()).isEqualTo(1L);
        assertThat(usage.label()).isEqualTo("Groceries");
        assertThat(usage.month()).isEqualTo("2026-11");
        assertThat(usage.spent()).isEqualByComparingTo("0");
        assertThat(usage.remaining()).isEqualByComparingTo("100");
        assertThat(usage.percentUsed()).isEqualByComparingTo("0.00");
        assertThat(usage.percentUsed().scale()).isEqualTo(2);
    }

    @Test
    void usageTreatsNullSumAsZero() {
        stubSpent(null);

        BudgetUsageDTO usage = budgetService.computeUsage(budget("2026-11", "50.00"));

        assertThat(usage.spent()).isEqualByComparingTo("0");
        assertThat(usage.remaining()).isEqualByComparingTo("50");
        assertThat(usage.percentUsed()).isEqualByComparingTo("0");
    }

    @Test
    void usageAtEightyPercent() {
        stubSpent("80.00");

        BudgetUsageDTO usage = budgetService.computeUsage(budget("2026-11", "100.00"));

        assertThat(usage.spent()).isEqualByComparingTo("80");
        assertThat(usage.remaining()).isEqualByComparingTo("20");
        assertThat(usage.percentUsed()).isEqualByComparingTo("80.00");
    }

    @Test
    void usageOverspentIsNotCapped() {
        stubSpent("150.00");

        BudgetUsageDTO usage = budgetService.computeUsage(budget("2026-11", "100.00"));

        assertThat(usage.percentUsed()).isEqualByComparingTo("150.00");
        assertThat(usage.remaining()).isEqualByComparingTo("-50");
    }

    @Test
    void usageRoundsPercentHalfUpToTwoDecimals() {
        stubSpent("1.00");
        assertThat(budgetService.computeUsage(budget("2026-11", "3.00")).percentUsed()).isEqualTo(new BigDecimal("33.33"));

        stubSpent("2.00");
        assertThat(budgetService.computeUsage(budget("2026-11", "3.00")).percentUsed()).isEqualTo(new BigDecimal("66.67"));
    }

    @Test
    void usageWindowIsTheUtcCalendarMonth() {
        stubSpent("0");
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);

        budgetService.computeUsage(budget("2026-11", "100.00"));

        verify(budgetRepository).sumSpent(eq(USER_ID), eq(LABEL_ID), from.capture(), to.capture());
        assertThat(from.getValue()).isEqualTo(Instant.parse("2026-11-01T00:00:00Z"));
        assertThat(to.getValue()).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
    }

    @Test
    void usageWindowRollsDecemberIntoJanuary() {
        stubSpent("0");
        ArgumentCaptor<Instant> from = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> to = ArgumentCaptor.forClass(Instant.class);

        budgetService.computeUsage(budget("2026-12", "100.00"));

        verify(budgetRepository).sumSpent(eq(USER_ID), eq(LABEL_ID), from.capture(), to.capture());
        assertThat(from.getValue()).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"));
        assertThat(to.getValue()).isEqualTo(Instant.parse("2027-01-01T00:00:00Z"));
    }

    @Test
    void usageOfSomeoneElsesBudgetIsEmpty() {
        User bob = new User();
        bob.setId(8L);
        bob.setLogin("bob");
        when(budgetRepository.findOneWithEagerRelationships(1L)).thenReturn(Optional.of(budget("2026-11", "100.00").user(bob)));

        assertThat(budgetService.usage(1L)).isEmpty();
        verify(budgetRepository, never()).sumSpent(anyLong(), anyLong(), any(), any());
    }

    @Test
    void adminSeesSomeoneElsesBudget() {
        authenticate("root", AuthoritiesConstants.ADMIN);
        when(budgetRepository.findOneWithEagerRelationships(1L)).thenReturn(Optional.of(budget("2026-11", "100.00")));

        assertThat(budgetService.findOne(1L)).isPresent();
    }

    @Test
    void createRejectsDuplicateLabelAndMonth() {
        when(userRepository.findOneByLogin("alice")).thenReturn(Optional.of(alice));
        when(budgetRepository.existsByUserIdAndLabelIdAndMonth(USER_ID, LABEL_ID, "2026-11")).thenReturn(true);
        Budget duplicate = budget("2026-11", "10.00").id(null).user(null);

        assertThatThrownBy(() -> budgetService.save(duplicate))
            .isInstanceOf(BudgetValidationException.class)
            .extracting("errorKey")
            .isEqualTo(BudgetValidationException.BUDGET_EXISTS);
        verify(budgetRepository, never()).save(any());
    }

    @Test
    void updateChecksUniquenessExcludingItself() {
        when(budgetRepository.findOneWithEagerRelationships(1L)).thenReturn(Optional.of(budget("2026-10", "100.00")));
        when(userRepository.findOneByLogin("alice")).thenReturn(Optional.of(alice));
        when(budgetRepository.existsByUserIdAndLabelIdAndMonthAndIdNot(USER_ID, LABEL_ID, "2026-11", 1L)).thenReturn(true);

        assertThatThrownBy(() -> budgetService.update(budget("2026-11", "100.00")))
            .isInstanceOf(BudgetValidationException.class)
            .extracting("errorKey")
            .isEqualTo(BudgetValidationException.BUDGET_EXISTS);
        verify(budgetRepository, never()).existsByUserIdAndLabelIdAndMonth(anyLong(), anyLong(), anyString());
    }

    @Test
    void createIgnoresClientSentOwnerForNonAdmins() {
        User bob = new User();
        bob.setId(8L);
        bob.setLogin("bob");
        when(userRepository.findOneByLogin("alice")).thenReturn(Optional.of(alice));
        when(budgetRepository.save(any(Budget.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Budget saved = budgetService.save(budget("2026-11", "10.00").id(null).user(bob));

        assertThat(saved.getUser()).isSameAs(alice);
    }
}
