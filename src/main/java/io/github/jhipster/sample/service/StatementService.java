package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.service.dto.LabelTotalDTO;
import io.github.jhipster.sample.service.dto.StatementAccountDTO;
import io.github.jhipster.sample.service.dto.StatementDTO;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Monthly statements of bank accounts.
 * <p>
 * {@code bank_account.balance} is the current balance, so balances are computed backwards from it:
 * {@code closing = balance - sum(operations dated after the month)} and {@code opening = closing - sum(month)}.
 * Months are cut in UTC.
 */
@Service
@Transactional(readOnly = true)
public class StatementService {

    private static final Logger LOG = LoggerFactory.getLogger(StatementService.class);

    public static final String ENTITY_NAME = "statement";

    public static final String UNLABELLED = "Unlabelled";

    private static final Pattern MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    private final AccountOwnershipService accountOwnershipService;

    private final OperationRepository operationRepository;

    private final Clock clock;

    public StatementService(AccountOwnershipService accountOwnershipService, OperationRepository operationRepository, Clock clock) {
        this.accountOwnershipService = accountOwnershipService;
        this.operationRepository = operationRepository;
        this.clock = clock;
    }

    /**
     * The statement of an account of the caller for a month.
     *
     * @param accountId the account.
     * @param month {@code YYYY-MM}; null or blank means the current month.
     * @return the statement.
     * @throws BusinessRuleException 404 {@code accountnotfound}, or 400 {@code invalidmonth}.
     */
    public StatementDTO statement(Long accountId, String month) {
        LOG.debug("Request to get the statement of BankAccount {} for {}", accountId, month);
        BankAccount account = accountOwnershipService.requireAccessible(accountId);
        YearMonth yearMonth = parseMonth(month);
        Instant from = startOf(yearMonth);
        Instant to = startOf(yearMonth.plusMonths(1));
        List<Operation> operations = operationRepository.findAllWithLabelsByBankAccountIdAndDateRange(account.getId(), from, to);
        BigDecimal sumAfter = operationRepository.sumAmountByBankAccountIdAndDateFrom(account.getId(), to);
        return compute(account, yearMonth, operations, sumAfter);
    }

    /**
     * @return the month, or the current UTC month for a null or blank value.
     * @throws BusinessRuleException 400 {@code invalidmonth} unless the value matches {@code YYYY-MM}.
     */
    public YearMonth parseMonth(String month) {
        if (month == null || month.isBlank()) {
            return YearMonth.now(clock.withZone(ZoneOffset.UTC));
        }
        if (!MONTH_PATTERN.matcher(month).matches()) {
            throw BusinessRuleException.badRequest("Month must use the format YYYY-MM", ENTITY_NAME, BusinessRuleException.INVALID_MONTH);
        }
        return YearMonth.parse(month);
    }

    /**
     * The statement maths, from the month's operations and the sum of the amounts dated after the month.
     */
    static StatementDTO compute(BankAccount account, YearMonth month, List<Operation> operations, BigDecimal sumAfter) {
        List<Operation> sorted = new ArrayList<>(operations);
        sorted.sort(
            Comparator.comparing(Operation::getDate).thenComparing(Operation::getId, Comparator.nullsLast(Comparator.naturalOrder()))
        );

        BigDecimal credits = BigDecimal.ZERO;
        BigDecimal debits = BigDecimal.ZERO;
        Map<Long, LabelAccumulator> byLabel = new LinkedHashMap<>();
        LabelAccumulator unlabelled = new LabelAccumulator(null, UNLABELLED);
        for (Operation operation : sorted) {
            BigDecimal amount = operation.getAmount();
            if (amount.signum() > 0) {
                credits = credits.add(amount);
            } else {
                debits = debits.add(amount);
            }
            if (operation.getLabels() == null || operation.getLabels().isEmpty()) {
                unlabelled.add(amount);
            } else {
                for (Label label : operation.getLabels()) {
                    byLabel.computeIfAbsent(label.getId(), id -> new LabelAccumulator(id, label.getLabel())).add(amount);
                }
            }
        }

        BigDecimal closing = account.getBalance().subtract(sumAfter == null ? BigDecimal.ZERO : sumAfter);
        BigDecimal opening = closing.subtract(credits.add(debits));

        List<LabelTotalDTO> labelTotals = new ArrayList<>(
            byLabel
                .values()
                .stream()
                .sorted(Comparator.comparing(a -> a.label, String.CASE_INSENSITIVE_ORDER))
                .map(LabelAccumulator::toDto)
                .toList()
        );
        if (unlabelled.count > 0) {
            labelTotals.add(unlabelled.toDto());
        }

        return new StatementDTO(
            new StatementAccountDTO(account.getId(), account.getName()),
            month.toString(),
            scale(opening),
            scale(closing),
            scale(credits),
            scale(debits),
            sorted,
            labelTotals
        );
    }

    static Instant startOf(YearMonth month) {
        return month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    static BigDecimal scale(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static final class LabelAccumulator {

        private final Long labelId;
        private final String label;
        private BigDecimal credits = BigDecimal.ZERO;
        private BigDecimal debits = BigDecimal.ZERO;
        private long count;

        private LabelAccumulator(Long labelId, String label) {
            this.labelId = labelId;
            this.label = label == null ? "" : label;
        }

        private void add(BigDecimal amount) {
            if (amount.signum() > 0) {
                credits = credits.add(amount);
            } else {
                debits = debits.add(amount);
            }
            count++;
        }

        private LabelTotalDTO toDto() {
            return new LabelTotalDTO(labelId, label, scale(credits), scale(debits), scale(credits.add(debits)), count);
        }
    }
}
