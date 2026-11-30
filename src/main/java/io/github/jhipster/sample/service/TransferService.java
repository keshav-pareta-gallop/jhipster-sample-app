package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.service.dto.TransferRequest;
import io.github.jhipster.sample.service.dto.TransferResult;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves money between two accounts of the same owner as a paired debit and credit, in one transaction.
 */
@Service
public class TransferService {

    private static final Logger LOG = LoggerFactory.getLogger(TransferService.class);

    private static final String ENTITY_NAME = "transfer";

    private final AccountOwnershipService accountOwnershipService;

    private final OperationPostingService operationPostingService;

    private final Clock clock;

    public TransferService(AccountOwnershipService accountOwnershipService, OperationPostingService operationPostingService, Clock clock) {
        this.accountOwnershipService = accountOwnershipService;
        this.operationPostingService = operationPostingService;
        this.clock = clock;
    }

    /**
     * Transfers {@code request.amount()} from the source to the target account. Both accounts are locked in ascending id
     * order (no deadlock between opposite transfers); any failure rolls back both legs.
     *
     * @param request the transfer request.
     * @return the posted debit and credit with the new balances.
     * @throws BusinessRuleException 400 {@code sameaccount}, 404 {@code accountnotfound} (missing, foreign, or - for
     * admins - accounts of two different owners) or 400 {@code insufficientfunds}.
     */
    @Transactional(rollbackFor = Exception.class)
    public TransferResult transfer(TransferRequest request) {
        LOG.debug("Request to transfer : {}", request);
        Long fromId = request.fromAccountId();
        Long toId = request.toAccountId();
        if (Objects.equals(fromId, toId)) {
            throw BusinessRuleException.badRequest(
                "Source and target accounts must be different",
                ENTITY_NAME,
                BusinessRuleException.SAME_ACCOUNT
            );
        }

        BankAccount first = accountOwnershipService.requireAccessibleForUpdate(Math.min(fromId, toId));
        BankAccount second = accountOwnershipService.requireAccessibleForUpdate(Math.max(fromId, toId));
        BankAccount from = first.getId().equals(fromId) ? first : second;
        BankAccount to = from == first ? second : first;
        if (!Objects.equals(ownerId(from.getUser()), ownerId(to.getUser()))) {
            // only reachable by admins: a transfer never crosses owners
            throw AccountOwnershipService.accountNotFound();
        }

        String transferRef = UUID.randomUUID().toString();
        Instant now = clock.instant();
        String description = StringUtils.trimToNull(request.description());
        Operation debit = operationPostingService.post(
            new Operation()
                .date(now)
                .description(description != null ? description : "Transfer to " + to.getName())
                .amount(request.amount().negate())
                .bankAccount(from)
                .transferRef(transferRef)
        );
        Operation credit = operationPostingService.post(
            new Operation()
                .date(now)
                .description(description != null ? description : "Transfer from " + from.getName())
                .amount(request.amount())
                .bankAccount(to)
                .transferRef(transferRef)
        );
        return new TransferResult(transferRef, debit, credit, from.getBalance(), to.getBalance());
    }

    private static Long ownerId(User user) {
        return user == null ? null : user.getId();
    }
}
