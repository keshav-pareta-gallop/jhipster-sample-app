package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.security.SecurityUtils;
import java.util.Objects;
import java.util.Optional;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ownership rules: a user only sees and changes bank accounts they own (and everything hanging off them);
 * {@code ROLE_ADMIN} bypasses ownership. Non-owned resources are reported as not found (404).
 */
@Service
@Transactional(readOnly = true)
public class OwnershipService {

    public static final String BANK_ACCOUNT = "bankAccount";

    private final UserRepository userRepository;
    private final BankAccountRepository bankAccountRepository;

    public OwnershipService(UserRepository userRepository, BankAccountRepository bankAccountRepository) {
        this.userRepository = userRepository;
        this.bankAccountRepository = bankAccountRepository;
    }

    public boolean isAdmin() {
        return SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN);
    }

    /** Login of the authenticated user; throws (401) when unauthenticated. */
    public String currentLogin() {
        return SecurityUtils.getCurrentUserLogin().orElseThrow(() -> new InsufficientAuthenticationException("Not authenticated"));
    }

    public Optional<User> currentUser() {
        return SecurityUtils.getCurrentUserLogin().flatMap(userRepository::findOneByLogin);
    }

    /** The authenticated user entity; throws (401) when unauthenticated or unknown. */
    public User requireCurrentUser() {
        return currentUser().orElseThrow(() -> new InsufficientAuthenticationException("Current user not found"));
    }

    public boolean canAccess(BankAccount bankAccount) {
        if (bankAccount == null) {
            return false;
        }
        if (isAdmin()) {
            return true;
        }
        User owner = bankAccount.getUser();
        return (
            owner != null &&
            SecurityUtils.getCurrentUserLogin()
                .map(login -> Objects.equals(login, owner.getLogin()))
                .orElse(false)
        );
    }

    /** @throws ResourceNotFoundException when the current user may not access the account. */
    public void assertCanAccess(BankAccount bankAccount) {
        if (!canAccess(bankAccount)) {
            throw new ResourceNotFoundException(BANK_ACCOUNT, bankAccount == null ? null : bankAccount.getId());
        }
    }

    /** Operations without a bank account are visible to admins only. */
    public boolean canAccess(Operation operation) {
        if (operation == null) {
            return false;
        }
        if (operation.getBankAccount() == null) {
            return isAdmin();
        }
        return canAccess(operation.getBankAccount());
    }

    /** @throws ResourceNotFoundException when the current user may not access the operation. */
    public void assertCanAccess(Operation operation) {
        if (!canAccess(operation)) {
            throw new ResourceNotFoundException("operation", operation == null ? null : operation.getId());
        }
    }

    /**
     * Loads an account (owner fetched) and checks the current user may access it.
     *
     * @throws ResourceNotFoundException when it does not exist or is not accessible.
     */
    public BankAccount requireAccessibleAccount(Long bankAccountId) {
        if (bankAccountId == null) {
            throw new ResourceNotFoundException(BANK_ACCOUNT, null);
        }
        BankAccount bankAccount = bankAccountRepository
            .findOneWithEagerRelationships(bankAccountId)
            .orElseThrow(() -> new ResourceNotFoundException(BANK_ACCOUNT, bankAccountId));
        assertCanAccess(bankAccount);
        return bankAccount;
    }
}
