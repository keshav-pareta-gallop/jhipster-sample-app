package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.service.dto.OperationSummaryDTO;
import io.github.jhipster.sample.service.dto.TransferRequestDTO;
import io.github.jhipster.sample.service.dto.TransferResultDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Moves money between two accounts of the same user as a paired debit and credit sharing a {@code transferRef}.
 * Everything happens in one transaction: any failure (insufficient funds, ownership, ...) rolls back both legs.
 */
@Service
public class TransferService {

    private static final Logger LOG = LoggerFactory.getLogger(TransferService.class);

    public static final String ERR_SAME_ACCOUNT = "error.sameaccount";
    public static final String ERR_DIFFERENT_OWNERS = "error.differentowners";
    public static final String ERR_INVALID_AMOUNT = "error.invalidamount";

    private static final int MAX_DESCRIPTION = 255;

    private final OwnershipService ownershipService;
    private final OperationPostingService operationPostingService;
    private final Clock clock;

    public TransferService(OwnershipService ownershipService, OperationPostingService operationPostingService, Clock clock) {
        this.ownershipService = ownershipService;
        this.operationPostingService = operationPostingService;
        this.clock = clock;
    }

    /**
     * Executes a transfer.
     *
     * @throws BankingRuleException invalid amount, same account, or (admin) accounts of different owners (400).
     * @throws ResourceNotFoundException an account does not exist or is not accessible (404).
     * @throws InsufficientFundsException the debit would breach the source overdraft limit (422); nothing is persisted.
     */
    @Transactional(rollbackFor = Exception.class)
    public TransferResultDTO transfer(TransferRequestDTO request) {
        LOG.debug("Request to transfer : {}", request);
        BigDecimal amount = request.amount();
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new BankingRuleException(ERR_INVALID_AMOUNT, "The amount must be greater than 0 with at most 2 decimals");
        }
        if (Objects.equals(request.fromAccountId(), request.toAccountId())) {
            throw new BankingRuleException(ERR_SAME_ACCOUNT, "The source and target accounts must be different");
        }
        BankAccount from = ownershipService.requireAccessibleAccount(request.fromAccountId());
        BankAccount to = ownershipService.requireAccessibleAccount(request.toAccountId());
        if (!Objects.equals(ownerId(from.getUser()), ownerId(to.getUser()))) {
            throw new BankingRuleException(ERR_DIFFERENT_OWNERS, "Transfers are only allowed between accounts of the same user");
        }

        // Lock both rows in ascending id order so concurrent transfers can never deadlock.
        if (from.getId() < to.getId()) {
            from = operationPostingService.lockAccount(from.getId());
            to = operationPostingService.lockAccount(to.getId());
        } else {
            to = operationPostingService.lockAccount(to.getId());
            from = operationPostingService.lockAccount(from.getId());
        }

        String transferRef = UUID.randomUUID().toString();
        Instant now = Instant.now(clock);
        String description = request.description() == null || request.description().isBlank() ? null : request.description().trim();
        BigDecimal scaled = amount.setScale(2, RoundingMode.UNNECESSARY);

        Operation debit = operationPostingService.post(
            new Operation()
                .date(now)
                .description(description != null ? description : truncate("Transfer to " + to.getName()))
                .amount(scaled.negate())
                .bankAccount(from)
                .transferRef(transferRef)
        );
        Operation credit = operationPostingService.post(
            new Operation()
                .date(now)
                .description(description != null ? description : truncate("Transfer from " + from.getName()))
                .amount(scaled)
                .bankAccount(to)
                .transferRef(transferRef)
        );
        LOG.info("Transfer {} of {} from account {} to account {}", transferRef, scaled, from.getId(), to.getId());
        return new TransferResultDTO(
            transferRef,
            OperationSummaryDTO.of(debit),
            OperationSummaryDTO.of(credit),
            debit.getBankAccount().getBalance(),
            credit.getBankAccount().getBalance()
        );
    }

    private static Long ownerId(User user) {
        return user == null ? null : user.getId();
    }

    private static String truncate(String value) {
        return value.length() <= MAX_DESCRIPTION ? value : value.substring(0, MAX_DESCRIPTION);
    }
}
