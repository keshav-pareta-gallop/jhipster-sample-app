package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.Budget;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BudgetRepository;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.security.SecurityUtils;
import io.github.jhipster.sample.service.dto.BudgetUsageDTO;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for managing {@link Budget}s with per-user ownership and usage calculation.
 * <p>
 * Admins see and manage every budget. Other users only see their own; a budget they do not own
 * is reported as absent (empty result, i.e. 404 in the REST layer).
 */
@Service
@Transactional
public class BudgetService {

    private static final Logger LOG = LoggerFactory.getLogger(BudgetService.class);

    private final BudgetRepository budgetRepository;
    private final LabelRepository labelRepository;
    private final OperationRepository operationRepository;
    private final UserRepository userRepository;

    public BudgetService(
        BudgetRepository budgetRepository,
        LabelRepository labelRepository,
        OperationRepository operationRepository,
        UserRepository userRepository
    ) {
        this.budgetRepository = budgetRepository;
        this.labelRepository = labelRepository;
        this.operationRepository = operationRepository;
        this.userRepository = userRepository;
    }

    /**
     * Create a budget owned by the current user. Any user sent in the body is ignored.
     */
    public Budget save(Budget budget) {
        LOG.debug("Request to save Budget : {}", budget);
        User owner = userRepository
            .findOneByLogin(currentLogin())
            .orElseThrow(() -> new AccessDeniedException("Current user not found"));
        budget.setUser(owner);
        budget.setLabel(resolveLabel(budget.getLabel()));
        if (budgetRepository.existsByUserIdAndLabelIdAndMonth(owner.getId(), budget.getLabel().getId(), budget.getMonth())) {
            throw BudgetValidationException.budgetExists();
        }
        return budgetRepository.saveAndFlush(budget);
    }

    /**
     * Full update of a visible budget. The original owner is kept.
     *
     * @return the updated budget, or empty if it does not exist or is not visible to the current user.
     */
    public Optional<Budget> update(Budget budget) {
        LOG.debug("Request to update Budget : {}", budget);
        return findVisible(budget.getId()).map(existing -> {
            Label label = resolveLabel(budget.getLabel());
            checkUnique(existing, label, budget.getMonth());
            existing.setMonth(budget.getMonth());
            existing.setLimitAmount(budget.getLimitAmount());
            existing.setLabel(label);
            return budgetRepository.saveAndFlush(existing);
        });
    }

    /**
     * Partial update of a visible budget: only non-null fields are applied. The original owner is kept.
     *
     * @return the updated budget, or empty if it does not exist or is not visible to the current user.
     */
    public Optional<Budget> partialUpdate(Budget budget) {
        LOG.debug("Request to partially update Budget : {}", budget);
        return findVisible(budget.getId()).map(existing -> {
            Label label = budget.getLabel() != null ? resolveLabel(budget.getLabel()) : existing.getLabel();
            String month = budget.getMonth() != null ? budget.getMonth() : existing.getMonth();
            checkUnique(existing, label, month);
            existing.setMonth(month);
            existing.setLabel(label);
            if (budget.getLimitAmount() != null) {
                existing.setLimitAmount(budget.getLimitAmount());
            }
            return budgetRepository.saveAndFlush(existing);
        });
    }

    /**
     * All budgets for an admin; only the current user's budgets otherwise.
     */
    @Transactional(readOnly = true)
    public List<Budget> findAll() {
        LOG.debug("Request to get all Budgets");
        if (isAdmin()) {
            return budgetRepository.findAllWithToOneRelationships();
        }
        return budgetRepository.findAllByUserLoginWithToOneRelationships(currentLogin());
    }

    @Transactional(readOnly = true)
    public Optional<Budget> findOne(Long id) {
        LOG.debug("Request to get Budget : {}", id);
        return findVisible(id);
    }

    /**
     * Delete a visible budget.
     *
     * @return true if deleted, false if it does not exist or is not visible to the current user.
     */
    public boolean delete(Long id) {
        LOG.debug("Request to delete Budget : {}", id);
        Optional<Budget> budget = findVisible(id);
        budget.ifPresent(budgetRepository::delete);
        return budget.isPresent();
    }

    /**
     * Usage of a visible budget: the sum of the budget owner's operations carrying the budget's label
     * within the budget month, as a UTC window {@code [YYYY-MM-01T00:00Z, next month 01T00:00Z)}.
     */
    @Transactional(readOnly = true)
    public Optional<BudgetUsageDTO> usage(Long id) {
        LOG.debug("Request to get usage of Budget : {}", id);
        return findVisible(id).map(budget -> {
            YearMonth month = YearMonth.parse(budget.getMonth());
            Instant from = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            Instant to = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
            BigDecimal spent = operationRepository.sumAmountForUserLabelBetween(
                budget.getUser().getId(),
                budget.getLabel().getId(),
                from,
                to
            );
            BudgetUsageCalculator.Result result = BudgetUsageCalculator.compute(budget.getLimitAmount(), spent);
            return new BudgetUsageDTO(
                budget.getId(),
                new BudgetUsageDTO.LabelRef(budget.getLabel().getId(), budget.getLabel().getLabel()),
                budget.getMonth(),
                budget.getLimitAmount(),
                result.spent(),
                result.remaining(),
                result.percentUsed()
            );
        });
    }

    private Optional<Budget> findVisible(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        if (isAdmin()) {
            return budgetRepository.findOneWithToOneRelationships(id);
        }
        return budgetRepository.findOneByIdAndUserLoginWithToOneRelationships(id, currentLogin());
    }

    /**
     * Uniqueness check for an update, run BEFORE the managed entity is modified: otherwise Hibernate would
     * auto-flush the pending change ahead of this query and hit the unique constraint instead.
     */
    private void checkUnique(Budget existing, Label label, String month) {
        if (budgetRepository.existsByUserIdAndLabelIdAndMonthAndIdNot(existing.getUser().getId(), label.getId(), month, existing.getId())) {
            throw BudgetValidationException.budgetExists();
        }
    }

    private Label resolveLabel(Label label) {
        if (label == null || label.getId() == null) {
            throw new BudgetValidationException("A budget needs an existing label", BudgetValidationException.LABEL_NOT_FOUND_KEY);
        }
        return labelRepository
            .findById(label.getId())
            .orElseThrow(() ->
                new BudgetValidationException("A budget needs an existing label", BudgetValidationException.LABEL_NOT_FOUND_KEY)
            );
    }

    private static boolean isAdmin() {
        return SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN);
    }

    private static String currentLogin() {
        return SecurityUtils.getCurrentUserLogin().orElseThrow(() -> new AccessDeniedException("No authenticated user"));
    }
}
