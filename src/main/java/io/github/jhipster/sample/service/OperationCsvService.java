package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.service.dto.ImportConfirmRequestDTO;
import io.github.jhipster.sample.service.dto.ImportPreviewDTO;
import io.github.jhipster.sample.service.dto.ImportResultDTO;
import io.github.jhipster.sample.service.dto.ImportRowDTO;
import io.github.jhipster.sample.service.dto.ImportRowDTO.Status;
import io.github.jhipster.sample.web.rest.errors.ErrorConstants;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.MappingIterator;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvReadFeature;
import tools.jackson.dataformat.csv.CsvSchema;
import tools.jackson.dataformat.csv.CsvWriteFeature;

/**
 * CSV export of a monthly statement and CSV import of operations (preview, then confirm).
 * <p>
 * Format (both ways, so an export can be re-imported): header {@code date;description;amount;labels},
 * ISO {@code yyyy-MM-dd} dates, {@code .} decimal separator, labels {@code |}-separated by name.
 * Import also accepts {@code ,} as column separator (detected from the header line), tolerates a UTF-8 BOM and
 * matches header names case-insensitively.
 * <p>
 * Every row is validated completely (all its errors are reported). A row is a duplicate when an existing operation of
 * the account, or an earlier row of the same file, has the same date, amount and description (trimmed, case-insensitive).
 * The preview never writes; confirm re-validates and saves all rows or none.
 */
@Service
@Transactional(readOnly = true)
public class OperationCsvService {

    private static final Logger LOG = LoggerFactory.getLogger(OperationCsvService.class);

    public static final int MAX_BYTES = 1024 * 1024;
    public static final int MAX_ROWS = 1000;
    public static final int MAX_DESCRIPTION = 255;
    public static final String HEADER_DATE = "date";
    public static final String HEADER_DESCRIPTION = "description";
    public static final String HEADER_AMOUNT = "amount";
    public static final String HEADER_LABELS = "labels";
    public static final List<String> HEADER = List.of(HEADER_DATE, HEADER_DESCRIPTION, HEADER_AMOUNT, HEADER_LABELS);

    /** Largest absolute amount fitting {@code decimal(21,2)}. */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999999999999.99");

    private static final CsvMapper CSV_MAPPER = CsvMapper.builder()
        .enable(CsvReadFeature.WRAP_AS_ARRAY)
        .enable(CsvWriteFeature.STRICT_CHECK_FOR_QUOTING)
        .build();

    private final OwnershipService ownershipService;
    private final StatementService statementService;
    private final OperationPostingService operationPostingService;
    private final OperationRepository operationRepository;
    private final LabelRepository labelRepository;
    private final Clock clock;

    public OperationCsvService(
        OwnershipService ownershipService,
        StatementService statementService,
        OperationPostingService operationPostingService,
        OperationRepository operationRepository,
        LabelRepository labelRepository,
        Clock clock
    ) {
        this.ownershipService = ownershipService;
        this.statementService = statementService;
        this.operationPostingService = operationPostingService;
        this.operationRepository = operationRepository;
        this.labelRepository = labelRepository;
        this.clock = clock;
    }

    /** A row as read from the file (or sent back by the client), before validation. */
    public record CsvRow(int line, String date, String description, String amount, List<String> labels) {}

    // ------------------------------------------------------------------ export

    /**
     * CSV of the operations of an accessible account in a month (operation rows only, date order).
     *
     * @throws ResourceNotFoundException when the account is not accessible (404).
     */
    public String exportStatement(Long bankAccountId, YearMonth month) {
        LOG.debug("Request to export statement of BankAccount {} for {} as CSV", bankAccountId, month);
        List<Operation> operations = statementService.monthOperations(bankAccountId, month);
        ZoneId zone = clock.getZone();
        CsvSchema schema = CsvSchema.emptySchema().withColumnSeparator(';').withLineSeparator("\n");
        StringWriter out = new StringWriter();
        try (var writer = CSV_MAPPER.writerFor(String[].class).with(schema).writeValues(out)) {
            writer.write(HEADER.toArray(String[]::new));
            for (Operation operation : operations) {
                String labels = operation
                    .getLabels()
                    .stream()
                    .map(Label::getLabel)
                    .sorted(Comparator.nullsLast(String::compareToIgnoreCase))
                    .reduce((a, b) -> a + "|" + b)
                    .orElse("");
                writer.write(new String[] {
                    operation.getDate() == null ? "" : operation.getDate().atZone(zone).toLocalDate().toString(),
                    operation.getDescription() == null ? "" : operation.getDescription(),
                    operation.getAmount() == null ? "" : operation.getAmount().setScale(2, RoundingMode.HALF_EVEN).toPlainString(),
                    labels,
                });
            }
        }
        return out.toString();
    }

    // ------------------------------------------------------------------ parsing

    /**
     * Reads a CSV file into raw rows (no business validation).
     *
     * @throws ResponseStatusException 413 when the file exceeds {@link #MAX_BYTES}.
     * @throws BankingRuleException 400 {@code error.csvinvalid} when the file is empty, not UTF-8, unreadable, has no
     * valid header or more than {@link #MAX_ROWS} rows.
     */
    public static List<CsvRow> parse(byte[] content) {
        if (content == null || content.length == 0) {
            throw invalid("The CSV file is empty");
        }
        if (content.length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The CSV file must not exceed 1 MB");
        }
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(content))
                .toString();
        } catch (CharacterCodingException e) {
            throw invalid("The CSV file must be UTF-8 encoded");
        }
        if (text.startsWith("﻿")) {
            text = text.substring(1);
        }
        int firstLineEnd = text.indexOf('\n');
        String headerLine = firstLineEnd < 0 ? text : text.substring(0, firstLineEnd);
        if (headerLine.isBlank()) {
            throw invalid("The CSV file must start with the header date;description;amount;labels");
        }
        char separator = headerLine.indexOf(';') >= 0 ? ';' : ',';

        List<CsvRow> rows = new ArrayList<>();
        CsvSchema schema = CsvSchema.emptySchema().withColumnSeparator(separator);
        try (MappingIterator<String[]> it = CSV_MAPPER.readerFor(String[].class).with(schema).readValues(text)) {
            Map<String, Integer> columns = header(it.hasNext() ? it.next() : new String[0]);
            int line = 1;
            while (it.hasNext()) {
                String[] record = it.next();
                line++;
                if (Arrays.stream(record).allMatch(v -> v == null || v.isBlank())) {
                    continue;
                }
                if (rows.size() >= MAX_ROWS) {
                    throw invalid("The CSV file must not contain more than " + MAX_ROWS + " rows");
                }
                String labels = column(record, columns.get(HEADER_LABELS));
                rows.add(
                    new CsvRow(
                        line,
                        column(record, columns.get(HEADER_DATE)),
                        column(record, columns.get(HEADER_DESCRIPTION)),
                        column(record, columns.get(HEADER_AMOUNT)),
                        splitLabels(labels)
                    )
                );
            }
        } catch (JacksonException e) {
            throw invalid("The CSV file could not be read: " + e.getOriginalMessage());
        }
        return rows;
    }

    private static Map<String, Integer> header(String[] record) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < record.length; i++) {
            String name = record[i] == null ? "" : record[i].trim().toLowerCase(Locale.ROOT);
            if (i == 0 && name.startsWith("﻿")) {
                name = name.substring(1);
            }
            if (HEADER.contains(name)) {
                columns.putIfAbsent(name, i);
            }
        }
        if (!columns.containsKey(HEADER_DATE) || !columns.containsKey(HEADER_DESCRIPTION) || !columns.containsKey(HEADER_AMOUNT)) {
            throw invalid("The CSV file must start with the header date;description;amount;labels");
        }
        return columns;
    }

    private static String column(String[] record, Integer index) {
        if (index == null || index >= record.length || record[index] == null) {
            return null;
        }
        String value = record[index].trim();
        return value.isEmpty() ? null : value;
    }

    private static List<String> splitLabels(String labels) {
        if (labels == null || labels.isBlank()) {
            return List.of();
        }
        return Arrays.stream(labels.split("\\|"))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
    }

    private static BankingRuleException invalid(String message) {
        return new BankingRuleException(ErrorConstants.ERR_CSV_INVALID, message);
    }

    // ------------------------------------------------------------------ preview

    /**
     * Validates a CSV file against an accessible account. Writes nothing.
     *
     * @throws ResourceNotFoundException when the account is not accessible (404).
     */
    public ImportPreviewDTO preview(Long bankAccountId, byte[] content, boolean includeDuplicates) {
        LOG.debug("Request to preview CSV import into BankAccount {}", bankAccountId);
        BankAccount account = ownershipService.requireAccessibleAccount(bankAccountId);
        List<CsvRow> rows = parse(content);
        List<ImportRowDTO> validated = validate(account.getId(), rows);
        return summarize(account, validated, includeDuplicates);
    }

    /**
     * Validates rows: every error of every row is reported; non-invalid rows are checked for duplicates against the
     * account's operations and against earlier rows of the same batch.
     */
    public List<ImportRowDTO> validate(Long bankAccountId, List<CsvRow> rows) {
        LocalDate today = LocalDate.now(clock);
        Map<String, Label> labelsByName = labelsByName();
        Map<String, Integer> seen = new HashMap<>();
        List<ImportRowDTO> result = new ArrayList<>(rows.size());

        for (CsvRow row : rows) {
            List<String> errors = new ArrayList<>();

            LocalDate date = null;
            if (row.date() == null || row.date().isBlank()) {
                errors.add("Date is required (yyyy-MM-dd)");
            } else {
                try {
                    date = LocalDate.parse(row.date().trim());
                    if (date.isAfter(today)) {
                        errors.add("Date " + date + " is in the future");
                    }
                } catch (DateTimeParseException e) {
                    errors.add("Invalid date '" + row.date() + "', expected yyyy-MM-dd");
                }
            }

            String description = row.description() == null ? null : row.description().trim();
            if (description == null || description.isEmpty()) {
                errors.add("Description is required");
            } else if (description.length() > MAX_DESCRIPTION) {
                errors.add("Description must not exceed " + MAX_DESCRIPTION + " characters");
            }

            BigDecimal amount = null;
            if (row.amount() == null || row.amount().isBlank()) {
                errors.add("Amount is required");
            } else {
                try {
                    amount = new BigDecimal(row.amount().trim());
                    if (amount.signum() == 0) {
                        errors.add("Amount must not be zero");
                    }
                    if (amount.stripTrailingZeros().scale() > 2) {
                        errors.add("Amount '" + row.amount().trim() + "' must have at most 2 decimals");
                    }
                    if (amount.abs().compareTo(MAX_AMOUNT) > 0) {
                        errors.add("Amount is too large");
                    }
                } catch (NumberFormatException e) {
                    errors.add("Invalid amount '" + row.amount() + "', expected a number like -12.50");
                }
            }

            List<String> labels =
                row.labels() == null
                    ? List.of()
                    : row
                          .labels()
                          .stream()
                          .map(String::trim)
                          .filter(s -> !s.isEmpty())
                          .toList();
            for (String label : labels) {
                if (!labelsByName.containsKey(label.toLowerCase(Locale.ROOT))) {
                    errors.add("Unknown label '" + label + "'");
                }
            }

            if (!errors.isEmpty()) {
                result.add(new ImportRowDTO(row.line(), date, description, amount, labels, Status.INVALID, errors));
                continue;
            }

            String key = date + "|" + amount.stripTrailingZeros().toPlainString() + "|" + description.toLowerCase(Locale.ROOT);
            Integer earlierLine = seen.putIfAbsent(key, row.line());
            Status status = Status.VALID;
            if (earlierLine != null) {
                status = Status.DUPLICATE;
                errors.add("Duplicate of line " + earlierLine + " of the file");
            } else if (existsInAccount(bankAccountId, date, amount, description)) {
                status = Status.DUPLICATE;
                errors.add("Duplicate of an existing operation");
            }
            result.add(new ImportRowDTO(row.line(), date, description, amount.setScale(2, RoundingMode.HALF_EVEN), labels, status, errors));
        }
        return result;
    }

    private boolean existsInAccount(Long bankAccountId, LocalDate date, BigDecimal amount, String description) {
        Instant from = date.atStartOfDay(clock.getZone()).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        return operationRepository
            .findDuplicateCandidates(bankAccountId, from, to, amount)
            .stream()
            .anyMatch(op -> op.getDescription() != null && op.getDescription().trim().equalsIgnoreCase(description));
    }

    private Map<String, Label> labelsByName() {
        Map<String, Label> byName = new HashMap<>();
        for (Label label : labelRepository.findAll()) {
            if (label.getLabel() != null) {
                byName.putIfAbsent(label.getLabel().trim().toLowerCase(Locale.ROOT), label);
            }
        }
        return byName;
    }

    private static ImportPreviewDTO summarize(BankAccount account, List<ImportRowDTO> rows, boolean includeDuplicates) {
        int valid = 0;
        int invalid = 0;
        int duplicates = 0;
        BigDecimal balance = account.getBalance() == null ? BigDecimal.ZERO : account.getBalance();
        for (ImportRowDTO row : rows) {
            switch (row.status()) {
                case VALID -> {
                    valid++;
                    balance = balance.add(row.amount());
                }
                case DUPLICATE -> {
                    duplicates++;
                    if (includeDuplicates) {
                        balance = balance.add(row.amount());
                    }
                }
                case INVALID -> invalid++;
            }
        }
        return new ImportPreviewDTO(rows, valid, invalid, duplicates, balance.setScale(2, RoundingMode.HALF_EVEN));
    }

    // ------------------------------------------------------------------ confirm

    /**
     * Re-validates the confirmed rows and posts them in date order, all or nothing.
     *
     * @throws BankingRuleException 400 {@code error.csvinvalid} when there is no row or any row is invalid.
     * @throws InsufficientFundsException 422 when the cumulative result breaches the overdraft limit.
     * @throws ResourceNotFoundException 404 when the account is not accessible.
     */
    @Transactional
    public ImportResultDTO confirm(Long bankAccountId, ImportConfirmRequestDTO request) {
        LOG.debug("Request to confirm CSV import into BankAccount {}", bankAccountId);
        BankAccount account = ownershipService.requireAccessibleAccount(bankAccountId);
        if (request == null || request.rows() == null || request.rows().isEmpty()) {
            throw invalid("There is no row to import");
        }
        if (request.rows().size() > MAX_ROWS) {
            throw invalid("At most " + MAX_ROWS + " rows can be imported at once");
        }
        List<CsvRow> rows = new ArrayList<>(request.rows().size());
        int line = 1;
        for (ImportConfirmRequestDTO.Row row : request.rows()) {
            line++;
            rows.add(
                new CsvRow(
                    line,
                    row == null || row.date() == null ? null : row.date().toString(),
                    row == null ? null : row.description(),
                    row == null || row.amount() == null ? null : row.amount().toPlainString(),
                    row == null || row.labels() == null ? List.of() : row.labels()
                )
            );
        }
        List<ImportRowDTO> validated = validate(account.getId(), rows);
        List<String> problems = validated
            .stream()
            .filter(r -> r.status() == Status.INVALID)
            .map(r -> "Row " + (r.line() - 1) + ": " + String.join(", ", r.errors()))
            .toList();
        if (!problems.isEmpty()) {
            throw invalid("Some rows are invalid, nothing was imported. " + String.join("; ", problems));
        }

        Map<String, Label> labelsByName = labelsByName();
        ZoneId zone = clock.getZone();
        int skipped = 0;
        List<ImportRowDTO> toPost = new ArrayList<>();
        for (ImportRowDTO row : validated) {
            if (row.status() == Status.DUPLICATE && !request.shouldIncludeDuplicates()) {
                skipped++;
            } else {
                toPost.add(row);
            }
        }
        // Stable sort: rows of the same day keep the file order.
        toPost.sort(Comparator.comparing(ImportRowDTO::date));
        for (ImportRowDTO row : toPost) {
            Set<Label> labels = new HashSet<>();
            row.labels().forEach(name -> labels.add(labelsByName.get(name.toLowerCase(Locale.ROOT))));
            operationPostingService.post(
                new Operation()
                    .date(row.date().atStartOfDay(zone).toInstant())
                    .description(row.description())
                    .amount(row.amount())
                    .bankAccount(account)
                    .labels(labels)
            );
        }
        // Same managed instance the posting service locked and updated.
        BigDecimal newBalance = account.getBalance() == null ? BigDecimal.ZERO : account.getBalance();
        return new ImportResultDTO(toPost.size(), skipped, newBalance.setScale(2, RoundingMode.HALF_EVEN));
    }
}
