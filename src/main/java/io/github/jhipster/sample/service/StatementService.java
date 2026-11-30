package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.service.dto.OperationSummaryDTO;
import io.github.jhipster.sample.service.dto.StatementDTO;
import io.github.jhipster.sample.service.dto.StatementDTO.LabelTotalDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monthly statement of a bank account.
 * <p>
 * Month bounds are {@code [first day 00:00, first day of next month 00:00)} in the {@link Clock} zone.
 * {@code opening = balance - Σ(amounts dated >= monthStart)}, {@code closing = opening + Σ(month amounts)}, so the
 * statement is consistent with the current balance even when older history does not reconcile.
 */
@Service
@Transactional(readOnly = true)
public class StatementService {

    private static final Logger LOG = LoggerFactory.getLogger(StatementService.class);

    public static final String ERR_INVALID_MONTH = "error.invalidmonth";
    public static final String UNLABELLED = "Unlabelled";

    private final OwnershipService ownershipService;
    private final OperationRepository operationRepository;
    private final Clock clock;

    public StatementService(OwnershipService ownershipService, OperationRepository operationRepository, Clock clock) {
        this.ownershipService = ownershipService;
        this.operationRepository = operationRepository;
        this.clock = clock;
    }

    /**
     * Parses {@code YYYY-MM}.
     *
     * @throws BankingRuleException (400 {@code error.invalidmonth}) when missing or malformed.
     */
    public static YearMonth parseMonth(String month) {
        if (month == null || !month.trim().matches("\\d{4}-\\d{2}")) {
            throw new BankingRuleException(ERR_INVALID_MONTH, "The month must use the format YYYY-MM");
        }
        try {
            return YearMonth.parse(month.trim());
        } catch (DateTimeParseException e) {
            throw new BankingRuleException(ERR_INVALID_MONTH, "The month must use the format YYYY-MM");
        }
    }

    /** Start (inclusive) of the month in the app zone. */
    public Instant monthStart(YearMonth month) {
        return month.atDay(1).atStartOfDay(clock.getZone()).toInstant();
    }

    /** End (exclusive) of the month in the app zone. */
    public Instant monthEnd(YearMonth month) {
        return month.plusMonths(1).atDay(1).atStartOfDay(clock.getZone()).toInstant();
    }

    /**
     * Operations of an accessible account in the month (date then id order, labels and recurring operation fetched).
     *
     * @throws ResourceNotFoundException when the account is not accessible (404).
     */
    public List<Operation> monthOperations(Long bankAccountId, YearMonth month) {
        ownershipService.requireAccessibleAccount(bankAccountId);
        return operationRepository.findByBankAccountIdAndDateRange(bankAccountId, monthStart(month), monthEnd(month));
    }

    /**
     * Builds the statement of an accessible account for a month.
     *
     * @throws ResourceNotFoundException when the account is not accessible (404).
     */
    public StatementDTO statement(Long bankAccountId, YearMonth month) {
        LOG.debug("Request to get statement of BankAccount {} for {}", bankAccountId, month);
        BankAccount account = ownershipService.requireAccessibleAccount(bankAccountId);
        Instant from = monthStart(month);
        List<Operation> operations = operationRepository.findByBankAccountIdAndDateRange(bankAccountId, from, monthEnd(month));

        BigDecimal balance = nz(account.getBalance());
        BigDecimal opening = balance.subtract(nz(operationRepository.sumAmountByBankAccountIdSince(bankAccountId, from)));
        BigDecimal credits = BigDecimal.ZERO;
        BigDecimal debits = BigDecimal.ZERO;
        Map<Long, Label> labelsById = new LinkedHashMap<>();
        Map<Long, BigDecimal[]> totals = new LinkedHashMap<>();
        BigDecimal[] unlabelled = null;

        for (Operation operation : operations) {
            BigDecimal amount = nz(operation.getAmount());
            if (amount.signum() >= 0) {
                credits = credits.add(amount);
            } else {
                debits = debits.add(amount);
            }
            if (operation.getLabels().isEmpty()) {
                if (unlabelled == null) {
                    unlabelled = zeroPair();
                }
                accumulate(unlabelled, amount);
            } else {
                for (Label label : operation.getLabels()) {
                    labelsById.putIfAbsent(label.getId(), label);
                    accumulate(totals.computeIfAbsent(label.getId(), id -> zeroPair()), amount);
                }
            }
        }

        List<LabelTotalDTO> labelTotals = new ArrayList<>();
        labelsById
            .values()
            .stream()
            .sorted(Comparator.comparing(Label::getLabel, Comparator.nullsLast(String::compareToIgnoreCase)).thenComparing(Label::getId))
            .forEach(label -> labelTotals.add(labelTotal(label.getId(), label.getLabel(), totals.get(label.getId()))));
        if (unlabelled != null) {
            labelTotals.add(labelTotal(null, UNLABELLED, unlabelled));
        }

        BigDecimal closing = opening.add(credits).add(debits);
        return new StatementDTO(
            account.getId(),
            account.getName(),
            month.toString(),
            scale(opening),
            scale(closing),
            scale(credits),
            scale(debits),
            operations.stream().map(OperationSummaryDTO::of).toList(),
            labelTotals
        );
    }

    private static BigDecimal[] zeroPair() {
        return new BigDecimal[] { BigDecimal.ZERO, BigDecimal.ZERO };
    }

    private static void accumulate(BigDecimal[] pair, BigDecimal amount) {
        if (amount.signum() >= 0) {
            pair[0] = pair[0].add(amount);
        } else {
            pair[1] = pair[1].add(amount);
        }
    }

    private static LabelTotalDTO labelTotal(Long id, String name, BigDecimal[] pair) {
        return new LabelTotalDTO(id, name, scale(pair[0]), scale(pair[1]), scale(pair[0].add(pair[1])));
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
