package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.service.dto.ImportConfirmRequestDTO;
import io.github.jhipster.sample.service.dto.ImportFieldErrorDTO;
import io.github.jhipster.sample.service.dto.ImportPreviewDTO;
import io.github.jhipster.sample.service.dto.ImportResultDTO;
import io.github.jhipster.sample.service.dto.ImportRowDTO;
import io.github.jhipster.sample.service.dto.ImportRowInputDTO;
import io.github.jhipster.sample.service.dto.ImportRowStatus;
import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stateless CSV import of operations: {@link #preview} validates every row and never writes; {@link #confirm} validates
 * the submitted rows again (the client is not trusted) and posts them through {@link OperationPostingService} in one
 * transaction.
 * <p>
 * Format: UTF-8 (optional BOM), header {@code date,description,amount,labels} (extra columns such as the statement
 * export's {@code balance} are ignored), delimiter {@code ,} or {@code ;} (auto-detected), at most 1 MB and 5,000 rows.
 */
@Service
@Transactional(rollbackFor = Exception.class)
public class OperationCsvImportService {

    private static final Logger LOG = LoggerFactory.getLogger(OperationCsvImportService.class);

    public static final String ENTITY_NAME = "operationImport";

    public static final long MAX_FILE_SIZE = 1024L * 1024L;

    public static final int MAX_ROWS = 5000;

    public static final List<String> REQUIRED_COLUMNS = List.of("date", "description", "amount", "labels");

    public static final String INVALID_FILE = "invalidfile";
    public static final String INVALID_ROWS = "invalidrows";
    public static final String TOO_MANY_ROWS = "toomanyrows";

    private static final Set<String> CSV_CONTENT_TYPES = Set.of(
        "text/csv",
        "text/plain",
        "application/csv",
        "application/vnd.ms-excel",
        "application/octet-stream"
    );

    private static final Pattern DAY = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}$");
    private static final Pattern DATE_TIME = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2})?Z$");
    private static final Pattern AMOUNT = Pattern.compile("^[+-]?\\d{1,19}(\\.\\d{1,2})?$");
    private static final Pattern NUMBER = Pattern.compile("^[+-]?\\d+(\\.\\d+)?$");
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private final AccountOwnershipService accountOwnershipService;

    private final OperationPostingService operationPostingService;

    private final OperationRepository operationRepository;

    private final LabelRepository labelRepository;

    public OperationCsvImportService(
        AccountOwnershipService accountOwnershipService,
        OperationPostingService operationPostingService,
        OperationRepository operationRepository,
        LabelRepository labelRepository
    ) {
        this.accountOwnershipService = accountOwnershipService;
        this.operationPostingService = operationPostingService;
        this.operationRepository = operationRepository;
        this.labelRepository = labelRepository;
    }

    /**
     * Parses and validates a CSV file for an account of the caller. Nothing is written.
     *
     * @param accountId the account to import into.
     * @param file the CSV file.
     * @return every row with its status.
     * @throws BusinessRuleException 404 {@code accountnotfound}, or 400 {@code invalidfile} / {@code toomanyrows}.
     */
    @Transactional(readOnly = true)
    public ImportPreviewDTO preview(Long accountId, MultipartFile file) {
        BankAccount account = accountOwnershipService.requireAccessible(accountId);
        List<ImportRowInputDTO> inputs = parse(file);
        List<ImportRowDTO> rows = validate(account, inputs).stream().map(ValidatedRow::row).toList();
        LOG.debug("Previewed {} CSV rows for BankAccount {}", rows.size(), accountId);
        return new ImportPreviewDTO(
            rows,
            count(rows, ImportRowStatus.VALID),
            count(rows, ImportRowStatus.DUPLICATE),
            count(rows, ImportRowStatus.ERROR)
        );
    }

    /**
     * Validates the submitted rows again and imports the VALID ones (plus the DUPLICATE ones if requested) in date order,
     * all or nothing.
     *
     * @param accountId the account to import into.
     * @param request the rows and whether duplicates are included.
     * @return how many rows were imported and skipped.
     * @throws BusinessRuleException 404 {@code accountnotfound}; 400 {@code invalidrows} if a row is invalid,
     * {@code toomanyrows}, or {@code insufficientfunds} naming the line that breaches the overdraft limit.
     */
    public ImportResultDTO confirm(Long accountId, ImportConfirmRequestDTO request) {
        BankAccount account = accountOwnershipService.requireAccessible(accountId);
        List<ImportRowInputDTO> inputs = request.rows() == null ? List.of() : request.rows();
        if (inputs.size() > MAX_ROWS) {
            throw tooManyRows();
        }
        List<ValidatedRow> validated = validate(account, inputs);
        validated
            .stream()
            .filter(row -> row.row().status() == ImportRowStatus.ERROR)
            .findFirst()
            .ifPresent(row -> {
                throw BusinessRuleException.badRequest(
                    "Line " + row.row().line() + " is not valid: " + describe(row.row().errors()),
                    ENTITY_NAME,
                    INVALID_ROWS
                );
            });

        List<ValidatedRow> toImport = validated
            .stream()
            .filter(
                row ->
                    row.row().status() == ImportRowStatus.VALID ||
                    (request.includesDuplicates() && row.row().status() == ImportRowStatus.DUPLICATE)
            )
            .sorted(
                Comparator.comparing(ValidatedRow::date).thenComparing(
                    row -> row.row().line(),
                    Comparator.nullsLast(Comparator.naturalOrder())
                )
            )
            .toList();
        for (ValidatedRow row : toImport) {
            try {
                operationPostingService.post(
                    new Operation()
                        .date(row.date())
                        .description(row.description())
                        .amount(row.amount())
                        .labels(new HashSet<>(row.labels()))
                        .bankAccount(account)
                );
            } catch (BusinessRuleException e) {
                // the whole import is rolled back; tell which line failed
                throw BusinessRuleException.badRequest(
                    "Line " + row.row().line() + ": " + e.getDefaultMessage(),
                    ENTITY_NAME,
                    e.getErrorKey()
                );
            }
        }
        LOG.debug("Imported {} of {} CSV rows into BankAccount {}", toImport.size(), inputs.size(), accountId);
        return new ImportResultDTO(toImport.size(), inputs.size() - toImport.size());
    }

    /**
     * Reads the raw rows of a CSV file, skipping the summary rows of the statement export.
     */
    List<ImportRowInputDTO> parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw invalidFile("The CSV file is empty");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw invalidFile("The CSV file is larger than 1 MB");
        }
        String contentType = file.getContentType() == null ? null : file.getContentType().split(";")[0].trim().toLowerCase(Locale.ROOT);
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (contentType != null && !CSV_CONTENT_TYPES.contains(contentType) && !filename.endsWith(".csv")) {
            throw invalidFile("Only CSV files (text/csv) can be imported");
        }

        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(file.getBytes()))
                .toString();
        } catch (CharacterCodingException e) {
            throw invalidFile("The CSV file must be encoded in UTF-8");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (content.startsWith("﻿")) {
            content = content.substring(1);
        }
        String firstLine = content.lines().findFirst().orElse("");
        char delimiter =
            firstLine
                .chars()
                .filter(c -> c == ';')
                .count() >
            firstLine
                .chars()
                .filter(c -> c == ',')
                .count()
                ? ';'
                : ',';

        CSVFormat format = CSVFormat.DEFAULT.builder()
            .setDelimiter(delimiter)
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreHeaderCase(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            .setAllowMissingColumnNames(true)
            .get();
        List<ImportRowInputDTO> rows = new ArrayList<>();
        try (CSVParser parser = CSVParser.builder().setReader(new StringReader(content)).setFormat(format).get()) {
            Map<String, Integer> header = parser.getHeaderMap();
            Set<String> columns = header
                .keySet()
                .stream()
                .map(c -> c.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
            if (!columns.containsAll(REQUIRED_COLUMNS)) {
                throw invalidFile("The CSV header must be " + String.join(",", REQUIRED_COLUMNS));
            }
            for (CSVRecord record : parser) {
                if (rows.size() >= MAX_ROWS) {
                    throw tooManyRows();
                }
                ImportRowInputDTO row = new ImportRowInputDTO(
                    (int) parser.getCurrentLineNumber(),
                    cell(record, "date"),
                    cell(record, "description"),
                    cell(record, "amount"),
                    cell(record, "labels")
                );
                if (!isExportSummaryRow(row)) {
                    rows.add(row);
                }
            }
        } catch (IOException | UncheckedIOException | IllegalStateException | IllegalArgumentException e) {
            throw invalidFile("The CSV file could not be read: " + e.getMessage());
        }
        return rows;
    }

    /**
     * Validates rows in order: field errors first, then duplicates against the database and earlier rows.
     */
    private List<ValidatedRow> validate(BankAccount account, List<ImportRowInputDTO> inputs) {
        Map<String, Label> labelsByName = labelRepository
            .findAll()
            .stream()
            .filter(label -> label.getLabel() != null)
            .collect(Collectors.toMap(label -> label.getLabel().trim().toLowerCase(Locale.ROOT), Function.identity(), (a, b) -> a));
        Map<String, Integer> lineByHash = new HashMap<>();
        List<ValidatedRow> result = new ArrayList<>();

        for (ImportRowInputDTO input : inputs) {
            List<ImportFieldErrorDTO> errors = new ArrayList<>();
            Instant date = parseDate(input.date(), errors);
            BigDecimal amount = parseAmount(input.amount(), errors);
            String description = input.description() == null || input.description().isBlank() ? null : input.description().trim();
            if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
                errors.add(new ImportFieldErrorDTO("description", "at most " + MAX_DESCRIPTION_LENGTH + " characters"));
            }
            Set<Label> labels = parseLabels(input.labels(), labelsByName, errors);

            if (!errors.isEmpty()) {
                result.add(new ValidatedRow(row(input, ImportRowStatus.ERROR, errors, null, null), date, amount, description, labels));
                continue;
            }

            String hash = OperationPostingService.importHash(account.getId(), date, amount, description);
            Integer earlierLine = lineByHash.putIfAbsent(hash, input.line() == null ? -1 : input.line());
            Long existingId = earlierLine != null ? null : findExistingDuplicate(account, date, amount, description, hash);
            ImportRowStatus status = earlierLine != null || existingId != null ? ImportRowStatus.DUPLICATE : ImportRowStatus.VALID;
            result.add(new ValidatedRow(row(input, status, List.of(), existingId, earlierLine), date, amount, description, labels));
        }
        return result;
    }

    private Long findExistingDuplicate(BankAccount account, Instant date, BigDecimal amount, String description, String hash) {
        Instant dayStart = date.truncatedTo(ChronoUnit.DAYS);
        List<Operation> matches = operationRepository.findDuplicates(
            account.getId(),
            dayStart,
            dayStart.plus(1, ChronoUnit.DAYS),
            amount,
            OperationPostingService.normalizeDescription(description)
        );
        if (!matches.isEmpty()) {
            return matches.getFirst().getId();
        }
        // operations whose stored hash matches but whose columns were edited since keep counting as duplicates
        return operationRepository.existsByBankAccountIdAndImportHash(account.getId(), hash) ? -1L : null;
    }

    private static Instant parseDate(String value, List<ImportFieldErrorDTO> errors) {
        if (value == null || value.isBlank()) {
            errors.add(new ImportFieldErrorDTO("date", "required"));
            return null;
        }
        try {
            if (DAY.matcher(value).matches()) {
                return LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant();
            }
            if (DATE_TIME.matcher(value).matches()) {
                return LocalDateTime.parse(value.substring(0, value.length() - 1)).toInstant(ZoneOffset.UTC);
            }
        } catch (DateTimeParseException e) {
            // reported below
        }
        errors.add(new ImportFieldErrorDTO("date", "invalid date, use yyyy-MM-dd or yyyy-MM-ddTHH:mm[:ss]Z"));
        return null;
    }

    private static BigDecimal parseAmount(String value, List<ImportFieldErrorDTO> errors) {
        if (value == null || value.isBlank()) {
            errors.add(new ImportFieldErrorDTO("amount", "required"));
            return null;
        }
        if (!AMOUNT.matcher(value).matches()) {
            String message;
            if (value.contains(",")) {
                message = "use '.' as the decimal separator";
            } else if (NUMBER.matcher(value).matches()) {
                message = "at most 2 decimals";
            } else {
                message = "not a number";
            }
            errors.add(new ImportFieldErrorDTO("amount", message));
            return null;
        }
        BigDecimal amount = new BigDecimal(value);
        if (amount.signum() == 0) {
            errors.add(new ImportFieldErrorDTO("amount", "must not be zero"));
            return null;
        }
        return amount;
    }

    private static Set<Label> parseLabels(String value, Map<String, Label> labelsByName, List<ImportFieldErrorDTO> errors) {
        Set<Label> labels = new LinkedHashSet<>();
        if (value == null || value.isBlank()) {
            return labels;
        }
        List<String> unknown = new ArrayList<>();
        for (String name : value.split("\\|")) {
            String trimmed = name.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            Label label = labelsByName.get(trimmed.toLowerCase(Locale.ROOT));
            if (label == null) {
                unknown.add("'" + trimmed + "'");
            } else {
                labels.add(label);
            }
        }
        if (!unknown.isEmpty()) {
            errors.add(new ImportFieldErrorDTO("labels", "unknown " + String.join(", ", unknown)));
        }
        return labels;
    }

    private static boolean isExportSummaryRow(ImportRowInputDTO row) {
        return (
            (row.date() == null || row.date().isEmpty()) &&
            (row.amount() == null || row.amount().isEmpty()) &&
            (StatementCsvExporter.OPENING_BALANCE.equals(row.description()) ||
                StatementCsvExporter.CLOSING_BALANCE.equals(row.description()))
        );
    }

    private static String cell(CSVRecord record, String column) {
        return record.isMapped(column) && record.isSet(column) ? record.get(column) : null;
    }

    private static ImportRowDTO row(
        ImportRowInputDTO input,
        ImportRowStatus status,
        List<ImportFieldErrorDTO> errors,
        Long duplicateOfOperationId,
        Integer duplicateOfLine
    ) {
        return new ImportRowDTO(
            input.line(),
            input.date(),
            input.description(),
            input.amount(),
            input.labels(),
            status,
            errors,
            duplicateOfOperationId != null && duplicateOfOperationId > 0 ? duplicateOfOperationId : null,
            duplicateOfLine
        );
    }

    private static long count(List<ImportRowDTO> rows, ImportRowStatus status) {
        return rows
            .stream()
            .filter(row -> row.status() == status)
            .count();
    }

    private static String describe(List<ImportFieldErrorDTO> errors) {
        return errors
            .stream()
            .map(error -> error.field() + ": " + error.message())
            .collect(Collectors.joining(", "));
    }

    private static BusinessRuleException invalidFile(String message) {
        return BusinessRuleException.badRequest(message, ENTITY_NAME, INVALID_FILE);
    }

    private static BusinessRuleException tooManyRows() {
        return BusinessRuleException.badRequest("A CSV import is limited to " + MAX_ROWS + " rows", ENTITY_NAME, TOO_MANY_ROWS);
    }

    private record ValidatedRow(ImportRowDTO row, Instant date, BigDecimal amount, String description, Set<Label> labels) {}
}
