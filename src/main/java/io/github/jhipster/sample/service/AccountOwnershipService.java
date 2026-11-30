package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.security.SecurityUtils;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Resolves bank accounts for the current caller: the owner (by login) or an admin may access an account.
 * Anything else is reported as 404 {@code accountnotfound}, so callers cannot tell which ids exist.
 */
@Service
@Transactional
public class AccountOwnershipService {

    private static final String ENTITY_NAME = "bankAccount";

    private final BankAccountRepository bankAccountRepository;

    public AccountOwnershipService(BankAccountRepository bankAccountRepository) {
        this.bankAccountRepository = bankAccountRepository;
    }

    /**
     * @return true if the caller has {@code ROLE_ADMIN}.
     */
    public boolean isAdmin() {
        return SecurityUtils.hasCurrentUserThisAuthority(AuthoritiesConstants.ADMIN);
    }

    /**
     * @return the login of the caller, if authenticated.
     */
    public Optional<String> currentLogin() {
        return SecurityUtils.getCurrentUserLogin();
    }

    /**
     * Returns the account (with its user loaded) if the caller owns it or is an admin.
     *
     * @param accountId the account id.
     * @return the account.
     * @throws BusinessRuleException 404 {@code accountnotfound} if the account is missing or owned by someone else.
     */
    @Transactional(readOnly = true)
    public BankAccount requireAccessible(Long accountId) {
        if (accountId == null) {
            throw accountNotFound();
        }
        Optional<BankAccount> account = isAdmin()
            ? bankAccountRepository.findOneWithEagerRelationships(accountId)
            : currentLogin().flatMap(login -> bankAccountRepository.findOneWithEagerRelationshipsByIdAndUserLogin(accountId, login));
        return account.orElseThrow(AccountOwnershipService::accountNotFound);
    }

    /**
     * Same as {@link #requireAccessible(Long)} but takes a {@code PESSIMISTIC_WRITE} lock on the account row.
     * Must run inside the caller's write transaction.
     */
    public BankAccount requireAccessibleForUpdate(Long accountId) {
        if (accountId == null) {
            throw accountNotFound();
        }
        return bankAccountRepository
            .findByIdForUpdate(accountId)
            .filter(this::canAccess)
            .orElseThrow(AccountOwnershipService::accountNotFound);
    }

    /**
     * @return true if the caller is an admin or the login of the account's user.
     */
    public boolean canAccess(BankAccount account) {
        if (account == null) {
            return false;
        }
        if (isAdmin()) {
            return true;
        }
        Optional<String> login = currentLogin();
        return login.isPresent() && account.getUser() != null && Objects.equals(login.orElseThrow(), account.getUser().getLogin());
    }

    public static BusinessRuleException accountNotFound() {
        return BusinessRuleException.notFound("Bank account not found", ENTITY_NAME, BusinessRuleException.ACCOUNT_NOT_FOUND);
    }
}
