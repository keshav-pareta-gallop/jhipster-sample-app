package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The single write path for operations: every create, update or delete of an {@link Operation} that belongs to a
 * bank account goes through here, so the stored balance and the overdraft rule
 * ({@code balance + amount >= -overdraftLimit}) are enforced in one place.
 * <p>
 * Accounts are locked with {@code PESSIMISTIC_WRITE} (ascending id when several are involved). Operations without a
 * bank account skip all balance logic. Ownership is not checked here: callers resolve accounts through
 * {@link AccountOwnershipService} first (scheduled postings have no caller).
 */
@Service
@Transactional(rollbackFor = Exception.class)
public class OperationPostingService {

    private static final Logger LOG = LoggerFactory.getLogger(OperationPostingService.class);

    private static final String ENTITY_NAME = "operation";

    private final OperationRepository operationRepository;

    private final BankAccountRepository bankAccountRepository;

    private final LabelRepository labelRepository;

    private final EntityManager entityManager;

    public OperationPostingService(
        OperationRepository operationRepository,
        BankAccountRepository bankAccountRepository,
        LabelRepository labelRepository,
        EntityManager entityManager
    ) {
        this.operationRepository = operationRepository;
        this.bankAccountRepository = bankAccountRepository;
        this.labelRepository = labelRepository;
        this.entityManager = entityManager;
    }

    /**
     * Posts a new operation: locks its account, applies the overdraft rule, updates the balance, computes the import
     * hash and saves the operation.
     *
     * @param operation the new operation (no id).
     * @return the saved operation.
     * @throws BusinessRuleException 400 {@code insufficientfunds} if a debit would breach the overdraft limit.
     */
    public Operation post(Operation operation) {
        LOG.debug("Request to post Operation : {}", operation);
        operation.setLabels(resolveLabels(operation.getLabels()));
        Long accountId = accountIdOf(operation);
        if (accountId == null) {
            operation.setBankAccount(null);
            operation.setImportHash(null);
            return operationRepository.save(operation);
        }
        BankAccount account = lock(accountId);
        applyDeltas(Map.of(accountId, operation.getAmount()), Map.of(accountId, account));
        operation.setBankAccount(account);
        operation.setImportHash(importHash(accountId, operation.getDate(), operation.getAmount(), operation.getDescription()));
        return operationRepository.save(operation);
    }

    /**
     * Updates an existing operation with the client-writable values of {@code desired} (date, description, amount,
     * bank account, labels). The old amount is reversed on the old account and the new amount applied to the new
     * account; every account whose balance goes down is re-checked against its overdraft limit.
     * Server-managed fields (recurring source, period, transfer reference) are kept.
     *
     * @param existing the managed operation to update.
     * @param desired the wanted state.
     * @return the saved operation.
     */
    public Operation update(Operation existing, Operation desired) {
        LOG.debug("Request to update Operation : {} -> {}", existing, desired);
        Long oldAccountId = accountIdOf(existing);
        Long newAccountId = accountIdOf(desired);

        Map<Long, BigDecimal> deltas = new TreeMap<>();
        if (oldAccountId != null) {
            deltas.merge(oldAccountId, existing.getAmount().negate(), BigDecimal::add);
        }
        if (newAccountId != null) {
            deltas.merge(newAccountId, desired.getAmount(), BigDecimal::add);
        }
        Map<Long, BankAccount> accounts = lockAll(deltas.keySet());
        applyDeltas(deltas, accounts);

        existing.setDate(desired.getDate());
        existing.setDescription(desired.getDescription());
        existing.setAmount(desired.getAmount());
        existing.setBankAccount(newAccountId == null ? null : accounts.get(newAccountId));
        existing.setLabels(resolveLabels(desired.getLabels()));
        existing.setImportHash(
            newAccountId == null ? null : importHash(newAccountId, existing.getDate(), existing.getAmount(), existing.getDescription())
        );
        return operationRepository.save(existing);
    }

    /**
     * Deletes an operation and reverses its amount on its account.
     *
     * @param existing the managed operation to delete.
     */
    public void delete(Operation existing) {
        LOG.debug("Request to delete Operation : {}", existing);
        Long accountId = accountIdOf(existing);
        if (accountId != null) {
            BankAccount account = lock(accountId);
            account.setBalance(account.getBalance().subtract(existing.getAmount()));
        }
        operationRepository.delete(existing);
    }

    /**
     * SHA-256 (hex) of {@code accountId|UTC day|amount (scale 2)|normalised description}, used to detect duplicate
     * operations on import.
     */
    public static String importHash(Long accountId, Instant date, BigDecimal amount, String description) {
        String day = date == null ? "" : date.atOffset(ZoneOffset.UTC).toLocalDate().toString();
        String scaledAmount = amount == null ? "" : amount.setScale(2, RoundingMode.HALF_EVEN).toPlainString();
        String key = accountId + "|" + day + "|" + scaledAmount + "|" + normalizeDescription(description);
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * Lower-cased, trimmed description; {@code null} becomes the empty string. Must match the fallback duplicate query
     * {@code lower(trim(coalesce(description, '')))}.
     */
    public static String normalizeDescription(String description) {
        return description == null ? "" : description.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * @return the exception raised when a posting would take the account below its overdraft limit.
     */
    public static BusinessRuleException insufficientFunds(BankAccount account, BigDecimal newBalance) {
        String message = String.format(
            Locale.ROOT,
            "Operation would take balance of '%s' to %s, below the overdraft limit of %s.",
            account.getName(),
            newBalance.setScale(2, RoundingMode.HALF_EVEN).toPlainString(),
            overdraftLimitOf(account).negate().setScale(2, RoundingMode.HALF_EVEN).toPlainString()
        );
        return BusinessRuleException.badRequest(message, ENTITY_NAME, BusinessRuleException.INSUFFICIENT_FUNDS);
    }

    /**
     * Checks every balance change first and only then applies them, so a rejected change leaves all accounts untouched.
     * Only decreases are checked: credits are never rejected.
     */
    private void applyDeltas(Map<Long, BigDecimal> deltas, Map<Long, BankAccount> accounts) {
        Map<BankAccount, BigDecimal> newBalances = new LinkedHashMap<>();
        deltas.forEach((accountId, delta) -> {
            BankAccount account = accounts.get(accountId);
            BigDecimal newBalance = account.getBalance().add(delta);
            if (delta.signum() < 0 && newBalance.compareTo(overdraftLimitOf(account).negate()) < 0) {
                throw insufficientFunds(account, newBalance);
            }
            newBalances.put(account, newBalance);
        });
        newBalances.forEach(BankAccount::setBalance);
    }

    private Map<Long, BankAccount> lockAll(Set<Long> accountIds) {
        // Ascending ids, so concurrent postings always lock in the same order (no deadlock).
        Map<Long, BankAccount> accounts = new TreeMap<>();
        new TreeSet<>(accountIds).forEach(id -> accounts.put(id, lock(id)));
        return accounts;
    }

    /**
     * {@code SELECT ... FOR UPDATE} on the account, then a refresh: the account may already sit in the persistence
     * context (e.g. loaded by the ownership check) with a balance read before the lock was taken.
     */
    private BankAccount lock(Long accountId) {
        BankAccount account = bankAccountRepository.findByIdForUpdate(accountId).orElseThrow(AccountOwnershipService::accountNotFound);
        entityManager.refresh(account);
        return account;
    }

    private Set<Label> resolveLabels(Set<Label> labels) {
        Set<Label> resolved = new HashSet<>();
        if (labels != null) {
            labels.stream().map(Label::getId).filter(Objects::nonNull).map(labelRepository::getReferenceById).forEach(resolved::add);
        }
        return resolved;
    }

    private static Long accountIdOf(Operation operation) {
        return operation.getBankAccount() == null ? null : operation.getBankAccount().getId();
    }

    private static BigDecimal overdraftLimitOf(BankAccount account) {
        return account.getOverdraftLimit() == null ? BigDecimal.ZERO : account.getOverdraftLimit();
    }
}
