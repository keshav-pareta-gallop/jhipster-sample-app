package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.RecurringOperationRepository;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for {@link RecurringOperation}: owner-scoped CRUD and the catch-up posting of due periods.
 */
@Service
@Transactional(rollbackFor = Exception.class)
public class RecurringOperationService {

    private static final Logger LOG = LoggerFactory.getLogger(RecurringOperationService.class);

    public static final String ENTITY_NAME = "recurringOperation";

    /** Upper bound of periods posted for one schedule in one run (about 27 years of daily periods). */
    private static final int MAX_PERIODS_PER_RUN = 10_000;

    private final RecurringOperationRepository recurringOperationRepository;

    private final OperationRepository operationRepository;

    private final LabelRepository labelRepository;

    private final AccountOwnershipService accountOwnershipService;

    private final RecurringOperationPeriodPoster periodPoster;

    public RecurringOperationService(
        RecurringOperationRepository recurringOperationRepository,
        OperationRepository operationRepository,
        LabelRepository labelRepository,
        AccountOwnershipService accountOwnershipService,
        RecurringOperationPeriodPoster periodPoster
    ) {
        this.recurringOperationRepository = recurringOperationRepository;
        this.operationRepository = operationRepository;
        this.labelRepository = labelRepository;
        this.accountOwnershipService = accountOwnershipService;
        this.periodPoster = periodPoster;
    }

    /**
     * Creates a schedule on an account of the caller. {@code nextRunDate} is set to {@code startDate}; a start date in
     * the past makes the next run catch up every missed period.
     */
    public RecurringOperation create(RecurringOperation recurringOperation) {
        LOG.debug("Request to create RecurringOperation : {}", recurringOperation);
        validate(recurringOperation);
        recurringOperation.setBankAccount(accountOwnershipService.requireAccessible(recurringOperation.getBankAccount().getId()));
        recurringOperation.setLabels(resolveLabels(recurringOperation.getLabels()));
        recurringOperation.setNextRunDate(recurringOperation.getStartDate());
        if (recurringOperation.getActive() == null) {
            recurringOperation.setActive(Boolean.TRUE);
        }
        return recurringOperationRepository.save(recurringOperation);
    }

    /**
     * Replaces the client-writable fields of a schedule. Until a first period has been posted, {@code nextRunDate}
     * follows {@code startDate}; afterwards it is kept.
     */
    public RecurringOperation update(RecurringOperation recurringOperation) {
        LOG.debug("Request to update RecurringOperation : {}", recurringOperation);
        RecurringOperation existing = requireAccessible(recurringOperation.getId());
        validate(recurringOperation);
        existing.setAmount(recurringOperation.getAmount());
        existing.setDescription(recurringOperation.getDescription());
        existing.setFrequency(recurringOperation.getFrequency());
        existing.setStartDate(recurringOperation.getStartDate());
        existing.setEndDate(recurringOperation.getEndDate());
        existing.setActive(recurringOperation.getActive() == null ? existing.getActive() : recurringOperation.getActive());
        existing.setBankAccount(accountOwnershipService.requireAccessible(recurringOperation.getBankAccount().getId()));
        existing.setLabels(resolveLabels(recurringOperation.getLabels()));
        recomputeNextRunDateBeforeFirstRun(existing);
        return recurringOperationRepository.save(existing);
    }

    /**
     * Updates the fields present in {@code patch} (amount, description, frequency, startDate, endDate, active).
     */
    public Optional<RecurringOperation> partialUpdate(RecurringOperation patch) {
        LOG.debug("Request to partially update RecurringOperation : {}", patch);
        RecurringOperation existing = requireAccessible(patch.getId());
        if (patch.getAmount() != null) {
            existing.setAmount(patch.getAmount());
        }
        if (patch.getDescription() != null) {
            existing.setDescription(patch.getDescription());
        }
        if (patch.getFrequency() != null) {
            existing.setFrequency(patch.getFrequency());
        }
        if (patch.getStartDate() != null) {
            existing.setStartDate(patch.getStartDate());
        }
        if (patch.getEndDate() != null) {
            existing.setEndDate(patch.getEndDate());
        }
        if (patch.getActive() != null) {
            existing.setActive(patch.getActive());
        }
        validate(existing);
        recomputeNextRunDateBeforeFirstRun(existing);
        return Optional.of(recurringOperationRepository.save(existing));
    }

    /**
     * Owner-scoped page of schedules; admins see all.
     */
    @Transactional(readOnly = true)
    public Page<RecurringOperation> findAll(Pageable pageable, boolean eagerload) {
        if (accountOwnershipService.isAdmin()) {
            return eagerload
                ? recurringOperationRepository.findAllWithEagerRelationships(pageable)
                : recurringOperationRepository.findAll(pageable);
        }
        String login = currentLogin();
        return eagerload
            ? recurringOperationRepository.findAllWithEagerRelationshipsByOwnerLogin(login, pageable)
            : recurringOperationRepository.findAllByOwnerLogin(login, pageable);
    }

    /**
     * Owner-scoped lookup; empty for another user's schedule.
     */
    @Transactional(readOnly = true)
    public Optional<RecurringOperation> findOne(Long id) {
        return accountOwnershipService.isAdmin()
            ? recurringOperationRepository.findOneWithEagerRelationships(id)
            : recurringOperationRepository.findOneWithEagerRelationshipsByIdAndOwnerLogin(id, currentLogin());
    }

    /**
     * Deletes a schedule. Operations it generated are kept ({@code recurring_operation_id} is set to null by the database).
     */
    public void delete(Long id) {
        LOG.debug("Request to delete RecurringOperation : {}", id);
        Optional<RecurringOperation> recurringOperation = accountOwnershipService.isAdmin()
            ? recurringOperationRepository.findById(id)
            : Optional.of(requireAccessible(id));
        recurringOperation.ifPresent(existing -> {
            operationRepository.detachFromRecurringOperation(existing.getId());
            recurringOperationRepository.delete(existing);
        });
    }

    /**
     * Posts every due period ({@code nextRunDate <= today}) of every active schedule, catching up missed periods.
     * Each period is posted in its own transaction. A schedule whose posting breaches the overdraft limit stops at that
     * period (its {@code nextRunDate} is not advanced) and is retried on the next run; other schedules are not affected.
     *
     * @param today the run date.
     * @return the number of periods handled.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int runDue(LocalDate today) {
        List<Long> dueIds = recurringOperationRepository.findAllActiveDue(today).stream().map(RecurringOperation::getId).toList();
        LOG.debug("Running {} due recurring operations for {}", dueIds.size(), today);
        int handled = 0;
        for (Long id : dueIds) {
            handled += runSchedule(id, today);
        }
        LOG.info("Recurring operations run for {}: {} schedule(s) due, {} period(s) handled", today, dueIds.size(), handled);
        return handled;
    }

    private int runSchedule(Long id, LocalDate today) {
        int handled = 0;
        try {
            while (handled < MAX_PERIODS_PER_RUN && periodPoster.postNextPeriod(id, today)) {
                handled++;
            }
        } catch (BusinessRuleException e) {
            if (BusinessRuleException.INSUFFICIENT_FUNDS.equals(e.getErrorKey())) {
                LOG.warn("Recurring operation {} skipped, will retry on the next run: {}", id, e.getDefaultMessage());
            } else {
                LOG.error("Recurring operation {} failed: {}", id, e.getDefaultMessage());
            }
        } catch (RuntimeException e) {
            LOG.error("Recurring operation {} failed", id, e);
        }
        return handled;
    }

    private RecurringOperation requireAccessible(Long id) {
        if (accountOwnershipService.isAdmin()) {
            return recurringOperationRepository
                .findOneWithEagerRelationships(id)
                .orElseThrow(() -> BusinessRuleException.badRequest("Entity not found", ENTITY_NAME, "idnotfound"));
        }
        return recurringOperationRepository
            .findOneWithEagerRelationshipsByIdAndOwnerLogin(id, currentLogin())
            .orElseThrow(() -> BusinessRuleException.notFound("Recurring operation not found", ENTITY_NAME, "idnotfound"));
    }

    private void validate(RecurringOperation recurringOperation) {
        if (recurringOperation.getAmount() != null && recurringOperation.getAmount().signum() == 0) {
            throw BusinessRuleException.badRequest("Amount must not be zero", ENTITY_NAME, BusinessRuleException.ZERO_AMOUNT);
        }
        if (
            recurringOperation.getEndDate() != null &&
            recurringOperation.getStartDate() != null &&
            recurringOperation.getEndDate().isBefore(recurringOperation.getStartDate())
        ) {
            throw BusinessRuleException.badRequest("End date must not be before start date", ENTITY_NAME, BusinessRuleException.DATE_RANGE);
        }
    }

    private void recomputeNextRunDateBeforeFirstRun(RecurringOperation recurringOperation) {
        if (operationRepository.countByRecurringOperationId(recurringOperation.getId()) == 0) {
            recurringOperation.setNextRunDate(recurringOperation.getStartDate());
        }
    }

    private Set<Label> resolveLabels(Set<Label> labels) {
        Set<Label> resolved = new HashSet<>();
        if (labels != null) {
            labels.stream().map(Label::getId).filter(Objects::nonNull).map(labelRepository::getReferenceById).forEach(resolved::add);
        }
        return resolved;
    }

    private String currentLogin() {
        return accountOwnershipService.currentLogin().orElseThrow(AccountOwnershipService::accountNotFound);
    }
}
