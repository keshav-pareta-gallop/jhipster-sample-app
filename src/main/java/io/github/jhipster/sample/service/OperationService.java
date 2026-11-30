package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.OperationRepository;
import java.util.Optional;
import java.util.function.Consumer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ownership-aware CRUD for {@link Operation}. Money moves through {@link OperationPostingService}.
 * Non-admins must reference an account they own; non-owned operations are reported as not found.
 */
@Service
@Transactional
public class OperationService {

    public static final String ERR_BANK_ACCOUNT_REQUIRED = "error.bankaccountrequired";

    private static final String ENTITY_NAME = "operation";

    private final OperationRepository operationRepository;
    private final OperationPostingService postingService;
    private final OwnershipService ownershipService;

    public OperationService(
        OperationRepository operationRepository,
        OperationPostingService postingService,
        OwnershipService ownershipService
    ) {
        this.operationRepository = operationRepository;
        this.postingService = postingService;
        this.ownershipService = ownershipService;
    }

    /**
     * Creates an operation and posts it on its account. Non-admins must give an account they own.
     */
    public Operation create(Operation operation) {
        operation.setBankAccount(resolveAccount(operation.getBankAccount()));
        // Server-managed fields: never taken from a manual request.
        operation.setRecurringOperation(null);
        operation.setOccurrenceDate(null);
        operation.setTransferRef(null);
        return postingService.post(operation);
    }

    /**
     * Full update (PUT): copies the updatable fields of {@code changed} onto the stored operation and applies the
     * balance delta. Read-only fields (recurring operation, occurrence date, transfer ref) are kept.
     */
    public Operation update(Operation changed) {
        Operation existing = requireAccessible(changed.getId());
        BankAccount newAccount = resolveAccount(changed.getBankAccount());
        return postingService.update(existing, op -> {
            op.setDate(changed.getDate());
            op.setDescription(changed.getDescription());
            op.setAmount(changed.getAmount());
            op.setBankAccount(newAccount);
            op.setLabels(changed.getLabels());
        });
    }

    /**
     * Partial update (PATCH): only non-null fields of {@code patch} are applied, then the balance delta.
     */
    public Operation partialUpdate(Operation patch) {
        Operation existing = requireAccessible(patch.getId());
        BankAccount newAccount = patch.getBankAccount() == null ? null : resolveAccount(patch.getBankAccount());
        return postingService.update(existing, op -> {
            updateIfPresent(op::setDate, patch.getDate());
            updateIfPresent(op::setDescription, patch.getDescription());
            updateIfPresent(op::setAmount, patch.getAmount());
            updateIfPresent(op::setBankAccount, newAccount);
        });
    }

    @Transactional(readOnly = true)
    public Page<Operation> findAll(Pageable pageable, boolean eagerload) {
        if (ownershipService.isAdmin()) {
            return eagerload ? operationRepository.findAllWithEagerRelationships(pageable) : operationRepository.findAll(pageable);
        }
        String login = ownershipService.currentLogin();
        return eagerload
            ? operationRepository.findAllWithEagerRelationshipsByUserLogin(login, pageable)
            : operationRepository.findAllByUserLogin(login, pageable);
    }

    /** The operation if it exists and is accessible, empty otherwise (non-owned = not found). */
    @Transactional(readOnly = true)
    public Optional<Operation> findOne(Long id) {
        return operationRepository.findOneWithEagerRelationships(id).filter(ownershipService::canAccess);
    }

    /** Deletes an accessible operation and reverts its amount on the account. */
    public void delete(Long id) {
        postingService.delete(requireAccessible(id));
    }

    /**
     * @throws ResourceNotFoundException when it does not exist or is not accessible.
     */
    public Operation requireAccessible(Long id) {
        Operation operation = operationRepository
            .findOneWithEagerRelationships(id)
            .orElseThrow(() -> new ResourceNotFoundException(ENTITY_NAME, id));
        ownershipService.assertCanAccess(operation);
        return operation;
    }

    /**
     * Resolves the account referenced by a request body to a managed, accessible entity. Non-admins must give one.
     */
    private BankAccount resolveAccount(BankAccount reference) {
        if (reference == null || reference.getId() == null) {
            if (ownershipService.isAdmin()) {
                return null;
            }
            throw new BankingRuleException(ERR_BANK_ACCOUNT_REQUIRED, "A bank account you own is required");
        }
        return ownershipService.requireAccessibleAccount(reference.getId());
    }

    private static <T> void updateIfPresent(Consumer<T> setter, T value) {
        if (value != null) {
            setter.accept(value);
        }
    }
}
