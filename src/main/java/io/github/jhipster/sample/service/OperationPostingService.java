package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place that moves money: every create/update/delete of an {@link Operation} that touches a
 * bank account's balance goes through here.
 * <p>
 * The account row is locked ({@code SELECT ... FOR UPDATE}) before the balance is read, the overdraft rule
 * ({@code balance + delta >= -overdraftLimit} for any debit) is enforced, the balance is adjusted and the
 * operation saved, all in the caller's transaction. Credits are always allowed. Operations without a bank
 * account skip the balance step.
 * <p>
 * This service does <b>not</b> check ownership (the scheduler has no user); callers must do it.
 */
@Service
@Transactional
public class OperationPostingService {

    private static final Logger LOG = LoggerFactory.getLogger(OperationPostingService.class);

    private final BankAccountRepository bankAccountRepository;
    private final OperationRepository operationRepository;
    private final EntityManager entityManager;

    public OperationPostingService(
        BankAccountRepository bankAccountRepository,
        OperationRepository operationRepository,
        EntityManager entityManager
    ) {
        this.bankAccountRepository = bankAccountRepository;
        this.operationRepository = operationRepository;
        this.entityManager = entityManager;
    }

    /**
     * Posts a new operation: locks its account, checks the overdraft rule, adjusts the balance and saves.
     *
     * @throws InsufficientFundsException when a debit would breach the overdraft limit (nothing changed).
     * @throws ResourceNotFoundException when the referenced bank account does not exist.
     */
    public Operation post(Operation operation) {
        LOG.debug("Posting Operation : {}", operation);
        Long accountId = accountId(operation);
        if (accountId != null) {
            BankAccount account = lockAccount(accountId);
            applyDelta(account, operation.getAmount());
            operation.setBankAccount(account);
        }
        return operationRepository.save(operation);
    }

    /**
     * Updates an existing (managed) operation and applies the balance delta.
     * <p>
     * {@code changes} mutates the operation (amount, account, ...). Same account: the account moves by
     * {@code newAmount - oldAmount}. Account changed: the old account is reverted by {@code -oldAmount} and the
     * new one gets {@code +newAmount}; both are locked in ascending id order and both are checked.
     *
     * @throws InsufficientFundsException when a resulting debit breaches an overdraft limit.
     */
    public Operation update(Operation existing, Consumer<Operation> changes) {
        Long oldAccountId = accountId(existing);
        BigDecimal oldAmount = nz(existing.getAmount());

        changes.accept(existing);

        Long newAccountId = accountId(existing);
        BigDecimal newAmount = nz(existing.getAmount());

        if (Objects.equals(oldAccountId, newAccountId)) {
            if (newAccountId != null) {
                BankAccount account = lockAccount(newAccountId);
                applyDelta(account, newAmount.subtract(oldAmount));
                existing.setBankAccount(account);
            }
        } else {
            BankAccount oldAccount = null;
            BankAccount newAccount = null;
            // Lock in ascending id order so concurrent postings can never deadlock.
            if (oldAccountId != null && (newAccountId == null || oldAccountId < newAccountId)) {
                oldAccount = lockAccount(oldAccountId);
                newAccount = newAccountId == null ? null : lockAccount(newAccountId);
            } else {
                newAccount = newAccountId == null ? null : lockAccount(newAccountId);
                oldAccount = oldAccountId == null ? null : lockAccount(oldAccountId);
            }
            if (oldAccount != null) {
                applyDelta(oldAccount, oldAmount.negate());
            }
            if (newAccount != null) {
                applyDelta(newAccount, newAmount);
            }
            existing.setBankAccount(newAccount);
        }
        return operationRepository.save(existing);
    }

    /**
     * Deletes an operation and reverts its amount on its account (removing a credit is checked like a debit).
     *
     * @throws InsufficientFundsException when reverting a credit would breach the overdraft limit.
     */
    public void delete(Operation operation) {
        Long accountId = accountId(operation);
        if (accountId != null) {
            BankAccount account = lockAccount(accountId);
            applyDelta(account, nz(operation.getAmount()).negate());
        }
        operationRepository.delete(operation);
    }

    /**
     * Locks the account row for the rest of the transaction.
     *
     * @throws ResourceNotFoundException when it does not exist.
     */
    public BankAccount lockAccount(Long bankAccountId) {
        BankAccount account = bankAccountRepository
            .findByIdForUpdate(bankAccountId)
            .orElseThrow(() -> new ResourceNotFoundException(OwnershipService.BANK_ACCOUNT, bankAccountId));
        // If the account was already in the persistence context (e.g. loaded for the ownership check before the
        // lock was taken) the query returns that instance unchanged, with a possibly stale balance. Re-read its
        // state now that the row is locked. Pending changes were auto-flushed by the query, so nothing is lost.
        entityManager.refresh(account);
        return account;
    }

    /**
     * Checks the overdraft rule for {@code delta} on a locked account and adjusts its balance.
     * A non-negative delta (credit) is always allowed.
     */
    public void applyDelta(BankAccount account, BigDecimal delta) {
        BigDecimal amount = nz(delta);
        BigDecimal balance = nz(account.getBalance());
        BigDecimal limit = nz(account.getOverdraftLimit());
        BigDecimal resulting = balance.add(amount);
        if (amount.signum() < 0 && resulting.compareTo(limit.negate()) < 0) {
            LOG.debug("Rejecting debit of {} on account {}: balance {} overdraft limit {}", amount, account.getId(), balance, limit);
            throw new InsufficientFundsException(account.getId(), resulting, limit, balance.add(limit));
        }
        account.setBalance(resulting);
        bankAccountRepository.save(account);
    }

    private static Long accountId(Operation operation) {
        return operation.getBankAccount() == null ? null : operation.getBankAccount().getId();
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
