package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.repository.BankAccountRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ownership-aware CRUD for {@link BankAccount}: non-admins only see and change their own accounts and always own
 * the accounts they create; the overdraft limit must be &ge; 0 and may not be set below the current negative balance.
 */
@Service
@Transactional
public class BankAccountService {

    public static final String ERR_OVERDRAFT_BELOW_BALANCE = "error.overdraftbelowbalance";
    public static final String ERR_NEGATIVE_OVERDRAFT = "error.negativeoverdraft";

    private final BankAccountRepository bankAccountRepository;
    private final OwnershipService ownershipService;
    private final OperationPostingService postingService;

    public BankAccountService(
        BankAccountRepository bankAccountRepository,
        OwnershipService ownershipService,
        OperationPostingService postingService
    ) {
        this.bankAccountRepository = bankAccountRepository;
        this.ownershipService = ownershipService;
        this.postingService = postingService;
    }

    /** Creates an account. Non-admins (and admins that give no owner) become the owner. */
    public BankAccount create(BankAccount bankAccount) {
        if (!ownershipService.isAdmin() || bankAccount.getUser() == null) {
            bankAccount.setUser(ownershipService.requireCurrentUser());
        }
        if (bankAccount.getOverdraftLimit() == null) {
            bankAccount.setOverdraftLimit(BigDecimal.ZERO);
        }
        checkWithinLimit(bankAccount);
        return bankAccountRepository.save(bankAccount);
    }

    /**
     * Full update (PUT). A null overdraft limit keeps the stored one; the owner can only be changed by an admin.
     */
    public BankAccount update(BankAccount changed) {
        ownershipService.requireAccessibleAccount(changed.getId());
        BankAccount existing = postingService.lockAccount(changed.getId());
        return apply(existing, account -> {
            account.setName(changed.getName());
            account.setBalance(changed.getBalance());
            if (changed.getOverdraftLimit() != null) {
                account.setOverdraftLimit(changed.getOverdraftLimit());
            }
            if (ownershipService.isAdmin() && changed.getUser() != null) {
                account.setUser(changed.getUser());
            }
        });
    }

    /** Partial update (PATCH): only non-null fields are applied. */
    public BankAccount partialUpdate(BankAccount patch) {
        ownershipService.requireAccessibleAccount(patch.getId());
        BankAccount existing = postingService.lockAccount(patch.getId());
        return apply(existing, account -> {
            updateIfPresent(account::setName, patch.getName());
            updateIfPresent(account::setBalance, patch.getBalance());
            updateIfPresent(account::setOverdraftLimit, patch.getOverdraftLimit());
        });
    }

    @Transactional(readOnly = true)
    public List<BankAccount> findAll(boolean eagerload) {
        if (ownershipService.isAdmin()) {
            return eagerload ? bankAccountRepository.findAllWithEagerRelationships() : bankAccountRepository.findAll();
        }
        return bankAccountRepository.findAllByUserLogin(ownershipService.currentLogin());
    }

    /** The account if it exists and is accessible, empty otherwise (non-owned = not found). */
    @Transactional(readOnly = true)
    public Optional<BankAccount> findOne(Long id) {
        return bankAccountRepository.findOneWithEagerRelationships(id).filter(ownershipService::canAccess);
    }

    public void delete(Long id) {
        bankAccountRepository.delete(ownershipService.requireAccessibleAccount(id));
    }

    private BankAccount apply(BankAccount existing, Consumer<BankAccount> changes) {
        BigDecimal oldBalance = existing.getBalance();
        BigDecimal oldLimit = existing.getOverdraftLimit();
        changes.accept(existing);
        boolean changedMoney = !sameAmount(oldBalance, existing.getBalance()) || !sameAmount(oldLimit, existing.getOverdraftLimit());
        if (changedMoney) {
            checkWithinLimit(existing);
        }
        return bankAccountRepository.save(existing);
    }

    private static void checkWithinLimit(BankAccount account) {
        BigDecimal limit = account.getOverdraftLimit() == null ? BigDecimal.ZERO : account.getOverdraftLimit();
        if (limit.signum() < 0) {
            throw new BankingRuleException(ERR_NEGATIVE_OVERDRAFT, "The overdraft limit must be greater than or equal to 0");
        }
        if (account.getBalance() != null && account.getBalance().compareTo(limit.negate()) < 0) {
            throw new BankingRuleException(
                ERR_OVERDRAFT_BELOW_BALANCE,
                "The overdraft limit of " +
                    limit.setScale(2, RoundingMode.HALF_EVEN).toPlainString() +
                    " does not cover the current balance of " +
                    account.getBalance().setScale(2, RoundingMode.HALF_EVEN).toPlainString() +
                    "."
            );
        }
    }

    private static boolean sameAmount(BigDecimal a, BigDecimal b) {
        return Objects.equals(a, b) || (a != null && b != null && a.compareTo(b) == 0);
    }

    private static <T> void updateIfPresent(Consumer<T> setter, T value) {
        if (value != null) {
            setter.accept(value);
        }
    }
}
