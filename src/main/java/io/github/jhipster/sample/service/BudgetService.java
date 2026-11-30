package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.Budget;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BudgetRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.security.SecurityUtils;
import io.github.jhipster.sample.service.dto.BudgetUsageDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service managing {@link Budget}: ownership, uniqueness and usage.
 * <p>
 * Non-admins only ever see their own budgets; any other budget behaves as if it did not exist.
 * Admins see and change every budget.
 */
@Service
@Transactional
public class BudgetService {

    private static final Logger LOG = LoggerFactory.getLogger(BudgetService.class);

    private static final Pattern MONTH = Pattern.compile(Budget.MONTH_PATTERN);

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final BudgetRepository budgetRepository;

    private final UserRepository userRepository;

    public BudgetService(BudgetRepository budgetRepository, UserRepository userRepository) {
        this.budgetRepository = budgetRepository;
        this.userRepository = userRepository;
    }

    /**
     * Create a budget. Non-admins always own it; an admin owns it unless they name another user.
     */
    public Budget save(Budget budget) {
        LOG.debug("Request to save Budget : {}", budget);
        budget.setUser(resolveOwner(budget.getUser(), null));
        checkLabel(budget);
        checkUnique(budget);
        return budgetRepository.save(budget);
    }

    /**
     * Replace a budget. Empty when the budget does not exist or the caller cannot see it.
     */
    public Optional<Budget> update(Budget budget) {
        LOG.debug("Request to update Budget : {}", budget);
        return findOne(budget.getId()).map(existing -> {
            budget.setUser(resolveOwner(budget.getUser(), existing.getUser()));
            checkLabel(budget);
            checkUnique(budget);
            return budgetRepository.save(budget);
        });
    }

    /**
     * Merge the non-null month, limitAmount and label into a budget. Empty when the caller cannot see it.
     */
    public Optional<Budget> partialUpdate(Budget budget) {
        LOG.debug("Request to partially update Budget : {}", budget);
        return findOne(budget.getId()).map(existing -> {
            // check a detached copy first: changing the managed entity before the exists query
            // would auto-flush a duplicate and fail on the DB constraint instead of a 400
            Budget merged = new Budget()
                .id(existing.getId())
                .month(budget.getMonth() != null ? budget.getMonth() : existing.getMonth())
                .limitAmount(budget.getLimitAmount() != null ? budget.getLimitAmount() : existing.getLimitAmount())
                .label(budget.getLabel() != null ? budget.getLabel() : existing.getLabel())
                .user(existing.getUser());
            checkFields(merged);
            checkLabel(merged);
            checkUnique(merged);
            existing.setMonth(merged.getMonth());
            existing.setLimitAmount(merged.getLimitAmount());
            existing.setLabel(merged.getLabel());
            return budgetRepository.save(existing);
        });
    }

    /**
     * All budgets for admins, otherwise the caller's own.
     */
    @Transactional(readOnly = true)
    public List<Budget> findAll() {
        LOG.debug("Request to get all Budgets");
        return isAdmin() ? budgetRepository.findAllWithEagerRelationships() : budgetRepository.findByUserIsCurrentUser();
    }

    /**
     * One budget, or empty when it does not exist or the caller cannot see it.
     */
    @Transactional(readOnly = true)
    public Optional<Budget> findOne(Long id) {
        LOG.debug("Request to get Budget : {}", id);
        if (id == null) {
            return Optional.empty();
        }
        return budgetRepository.findOneWithEagerRelationships(id).filter(this::canAccess);
    }

    /**
     * Delete a budget. Returns false when it does not exist or the caller cannot see it.
     */
    public boolean delete(Long id) {
        LOG.debug("Request to delete Budget : {}", id);
        Optional<Budget> budget = findOne(id);
        budget.ifPresent(budgetRepository::delete);
        return budget.isPresent();
    }

    /**
     * Usage of a budget, or empty when it does not exist or the caller cannot see it.
     */
    @Transactional(readOnly = true)
    public Optional<BudgetUsageDTO> usage(Long id) {
        LOG.debug("Request to get usage of Budget : {}", id);
        return findOne(id).map(this::computeUsage);
    }

    BudgetUsageDTO computeUsage(Budget budget) {
        YearMonth month = YearMonth.parse(budget.getMonth());
        Instant from = startOf(month);
        Instant to = startOf(month.plusMonths(1));
        BigDecimal spent = budgetRepository.sumSpent(budget.getUser().getId(), budget.getLabel().getId(), from, to);
        if (spent == null) {
            spent = BigDecimal.ZERO;
        }
        BigDecimal limit = budget.getLimitAmount();
        BigDecimal remaining = limit.subtract(spent);
        BigDecimal percentUsed = spent.multiply(HUNDRED).divide(limit, 2, RoundingMode.HALF_UP);
        return new BudgetUsageDTO(budget.getId(), budget.getLabel().getLabel(), budget.getMonth(), limit, spent, remaining, percentUsed);
    }

    private static Instant startOf(YearMonth month) {
        return month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private boolean isAdmin() {
        return SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN);
    }

    private boolean canAccess(Budget budget) {
        if (isAdmin()) {
            return true;
        }
        Optional<String> login = SecurityUtils.getCurrentUserLogin();
        return budget.getUser() != null && login.isPresent() && login.get().equals(budget.getUser().getLogin());
    }

    /**
     * Non-admins always get themselves. Admins get the requested user, else the existing owner, else themselves.
     */
    private User resolveOwner(User requested, User existingOwner) {
        if (!isAdmin()) {
            return currentUser();
        }
        if (requested != null && requested.getId() != null) {
            return userRepository
                .findById(requested.getId())
                .orElseThrow(() -> new BudgetValidationException("Unknown user", BudgetValidationException.USER_INVALID));
        }
        return existingOwner != null ? existingOwner : currentUser();
    }

    private User currentUser() {
        return SecurityUtils.getCurrentUserLogin()
            .flatMap(userRepository::findOneByLogin)
            .orElseThrow(() -> new IllegalStateException("Current user not found"));
    }

    private static void checkFields(Budget budget) {
        if (budget.getMonth() == null || !MONTH.matcher(budget.getMonth()).matches()) {
            throw new BudgetValidationException("Month must use the format YYYY-MM", BudgetValidationException.MONTH_INVALID);
        }
        if (budget.getLimitAmount() == null || budget.getLimitAmount().signum() <= 0) {
            throw new BudgetValidationException("Limit must be greater than 0", BudgetValidationException.LIMIT_INVALID);
        }
    }

    private static void checkLabel(Budget budget) {
        if (budget.getLabel() == null || budget.getLabel().getId() == null) {
            throw new BudgetValidationException("A label is required", BudgetValidationException.LABEL_INVALID);
        }
    }

    private void checkUnique(Budget budget) {
        Long userId = budget.getUser().getId();
        Long labelId = budget.getLabel().getId();
        boolean exists =
            budget.getId() == null
                ? budgetRepository.existsByUserIdAndLabelIdAndMonth(userId, labelId, budget.getMonth())
                : budgetRepository.existsByUserIdAndLabelIdAndMonthAndIdNot(userId, labelId, budget.getMonth(), budget.getId());
        if (exists) {
            throw new BudgetValidationException(
                "A budget already exists for this label and month",
                BudgetValidationException.BUDGET_EXISTS
            );
        }
    }
}
