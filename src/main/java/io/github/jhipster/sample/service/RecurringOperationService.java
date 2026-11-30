package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.RecurringOperationRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ownership-aware CRUD for {@link RecurringOperation}.
 * <p>
 * Rules: the bank account must be accessible to the caller (404 otherwise); amount non-zero with at most 2
 * decimals; end date not before the start date. {@code nextRunDate} is server-managed: the start date on create
 * (a past start date is caught up by the scheduler); when the start date or frequency changes, or a stopped schedule
 * is re-activated, it jumps to the first period on or after today that was not already posted (no back-fill).
 */
@Service
@Transactional
public class RecurringOperationService {

    public static final String ENTITY_NAME = "recurringOperation";
    public static final String ERR_NON_ZERO_AMOUNT = "error.nonzeroamount";
    public static final String ERR_INVALID_DATE_RANGE = "error.invaliddaterange";
    public static final String ERR_BANK_ACCOUNT_REQUIRED = OperationService.ERR_BANK_ACCOUNT_REQUIRED;

    private static final Logger LOG = LoggerFactory.getLogger(RecurringOperationService.class);

    private final RecurringOperationRepository recurringOperationRepository;
    private final OperationRepository operationRepository;
    private final LabelRepository labelRepository;
    private final OwnershipService ownershipService;
    private final Clock clock;

    public RecurringOperationService(
        RecurringOperationRepository recurringOperationRepository,
        OperationRepository operationRepository,
        LabelRepository labelRepository,
        OwnershipService ownershipService,
        Clock clock
    ) {
        this.recurringOperationRepository = recurringOperationRepository;
        this.operationRepository = operationRepository;
        this.labelRepository = labelRepository;
        this.ownershipService = ownershipService;
        this.clock = clock;
    }

    /** Creates a schedule on an accessible account; {@code nextRunDate} = start date. */
    public RecurringOperation create(RecurringOperation request) {
        LOG.debug("Request to create RecurringOperation : {}", request);
        RecurringOperation entity = new RecurringOperation()
            .bankAccount(resolveAccount(request.getBankAccount()))
            .amount(request.getAmount())
            .description(request.getDescription())
            .frequency(request.getFrequency())
            .startDate(request.getStartDate())
            .endDate(request.getEndDate())
            .active(request.getActive() == null ? Boolean.TRUE : request.getActive())
            .labels(resolveLabels(request.getLabels()));
        validate(entity);
        entity.setNextRunDate(entity.getStartDate());
        return recurringOperationRepository.save(entity);
    }

    /** Full update (PUT): every updatable field is copied from {@code changed}. */
    public RecurringOperation update(RecurringOperation changed) {
        LOG.debug("Request to update RecurringOperation : {}", changed);
        RecurringOperation existing = requireAccessible(changed.getId());
        Snapshot before = new Snapshot(existing);
        existing.setBankAccount(resolveAccount(changed.getBankAccount()));
        existing.setAmount(changed.getAmount());
        existing.setDescription(changed.getDescription());
        existing.setFrequency(changed.getFrequency());
        existing.setStartDate(changed.getStartDate());
        existing.setEndDate(changed.getEndDate());
        existing.setActive(changed.getActive() == null ? before.active : changed.getActive());
        existing.setLabels(resolveLabels(changed.getLabels()));
        return finishUpdate(existing, before);
    }

    /** Partial update (PATCH): only non-null fields are applied ({@code endDate} cannot be cleared this way). */
    public RecurringOperation partialUpdate(RecurringOperation patch) {
        LOG.debug("Request to partially update RecurringOperation : {}", patch);
        RecurringOperation existing = requireAccessible(patch.getId());
        Snapshot before = new Snapshot(existing);
        if (patch.getBankAccount() != null) {
            existing.setBankAccount(resolveAccount(patch.getBankAccount()));
        }
        Optional.ofNullable(patch.getAmount()).ifPresent(existing::setAmount);
        Optional.ofNullable(patch.getDescription()).ifPresent(existing::setDescription);
        Optional.ofNullable(patch.getFrequency()).ifPresent(existing::setFrequency);
        Optional.ofNullable(patch.getStartDate()).ifPresent(existing::setStartDate);
        Optional.ofNullable(patch.getEndDate()).ifPresent(existing::setEndDate);
        Optional.ofNullable(patch.getActive()).ifPresent(existing::setActive);
        return finishUpdate(existing, before);
    }

    /**
     * Admins see all schedules, users those of their own accounts. With {@code bankAccountId} only that account's
     * schedules (404 when the account is not accessible).
     */
    @Transactional(readOnly = true)
    public Page<RecurringOperation> findAll(Pageable pageable, Long bankAccountId) {
        Page<RecurringOperation> page;
        if (bankAccountId != null) {
            ownershipService.requireAccessibleAccount(bankAccountId);
            page = recurringOperationRepository.findByBankAccountId(bankAccountId, pageable);
        } else if (ownershipService.isAdmin()) {
            page = recurringOperationRepository.findAllWithToOneRelationships(pageable);
        } else {
            page = recurringOperationRepository.findByBankAccountUserLogin(ownershipService.currentLogin(), pageable);
        }
        return recurringOperationRepository.fetchBagRelationships(page);
    }

    /** The schedule if it exists and is accessible, empty otherwise. */
    @Transactional(readOnly = true)
    public Optional<RecurringOperation> findOne(Long id) {
        return recurringOperationRepository.findOneWithEagerRelationships(id).filter(ro -> ownershipService.canAccess(ro.getBankAccount()));
    }

    /** Deletes an accessible schedule; operations it already posted are kept (unlinked). */
    public void delete(Long id) {
        requireAccessible(id);
        // Unlinks the generated operations and clears the persistence context, then deletes the reloaded schedule.
        operationRepository.detachRecurringOperation(id);
        recurringOperationRepository.deleteById(id);
    }

    /** @throws ResourceNotFoundException when it does not exist or is not accessible. */
    public RecurringOperation requireAccessible(Long id) {
        return findOne(id).orElseThrow(() -> new ResourceNotFoundException(ENTITY_NAME, id));
    }

    /**
     * The first occurrence on or after {@code date} that has not already been posted.
     */
    public LocalDate firstUnpostedOnOrAfter(RecurringOperation recurringOperation, LocalDate date) {
        LocalDate candidate = RecurrenceDates.firstOnOrAfter(recurringOperation.getStartDate(), recurringOperation.getFrequency(), date);
        if (recurringOperation.getId() != null) {
            while (operationRepository.existsByRecurringOperationIdAndOccurrenceDate(recurringOperation.getId(), candidate)) {
                candidate = RecurrenceDates.next(recurringOperation.getStartDate(), recurringOperation.getFrequency(), candidate);
            }
        }
        return candidate;
    }

    private RecurringOperation finishUpdate(RecurringOperation existing, Snapshot before) {
        validate(existing);
        LocalDate today = LocalDate.now(clock);
        boolean scheduleChanged =
            !Objects.equals(before.startDate, existing.getStartDate()) || !Objects.equals(before.frequency, existing.getFrequency());
        boolean reactivated = !Boolean.TRUE.equals(before.active) && Boolean.TRUE.equals(existing.getActive());
        if (scheduleChanged || reactivated) {
            existing.setNextRunDate(firstUnpostedOnOrAfter(existing, today));
        }
        if (
            Boolean.TRUE.equals(existing.getActive()) &&
            existing.getEndDate() != null &&
            existing.getNextRunDate() != null &&
            existing.getNextRunDate().isAfter(existing.getEndDate())
        ) {
            // Nothing left to post before the end date.
            existing.setActive(false);
        }
        return recurringOperationRepository.save(existing);
    }

    private static void validate(RecurringOperation ro) {
        BigDecimal amount = ro.getAmount();
        if (amount == null || amount.signum() == 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new BankingRuleException(ERR_NON_ZERO_AMOUNT, "The amount must be non-zero with at most 2 decimals");
        }
        if (ro.getStartDate() != null && ro.getEndDate() != null && ro.getEndDate().isBefore(ro.getStartDate())) {
            throw new BankingRuleException(ERR_INVALID_DATE_RANGE, "The end date must not be before the start date");
        }
    }

    private BankAccount resolveAccount(BankAccount reference) {
        if (reference == null || reference.getId() == null) {
            throw new BankingRuleException(ERR_BANK_ACCOUNT_REQUIRED, "A bank account you own is required");
        }
        return ownershipService.requireAccessibleAccount(reference.getId());
    }

    private Set<Label> resolveLabels(Set<Label> labels) {
        if (labels == null || labels.isEmpty()) {
            return new HashSet<>();
        }
        Set<Long> ids = labels.stream().map(Label::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        return new HashSet<>(labelRepository.findAllById(ids));
    }

    private record Snapshot(LocalDate startDate, Object frequency, Boolean active) {
        Snapshot(RecurringOperation ro) {
            this(ro.getStartDate(), ro.getFrequency(), ro.getActive());
        }
    }
}
