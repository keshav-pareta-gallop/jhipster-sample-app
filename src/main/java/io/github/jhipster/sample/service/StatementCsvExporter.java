package io.github.jhipster.sample.service;

import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.service.dto.StatementDTO;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.stream.Collectors;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Service;

/**
 * Writes a statement as CSV: {@code date,description,amount,labels,balance} with a running balance, followed by summary
 * rows for the opening and closing balances. The first four columns match the import format, so a file can be
 * re-imported (the summary rows are skipped by the importer).
 * <p>
 * Text cells starting with {@code = + - @} (or a tab / carriage return) are prefixed with {@code '} to prevent formula
 * injection in spreadsheets; numeric cells (amount, balance) are written as plain numbers.
 */
@Service
public class StatementCsvExporter {

    public static final String[] HEADER = { "date", "description", "amount", "labels", "balance" };

    public static final String OPENING_BALANCE = "Opening balance";

    public static final String CLOSING_BALANCE = "Closing balance";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    /**
     * @param statement the statement.
     * @return the CSV content.
     */
    public String export(StatementDTO statement) {
        StringWriter out = new StringWriter();
        try (CSVPrinter printer = new CSVPrinter(out, CSVFormat.DEFAULT.builder().setHeader(HEADER).get())) {
            BigDecimal balance = statement.openingBalance();
            for (Operation operation : statement.operations()) {
                balance = balance.add(operation.getAmount());
                printer.printRecord(
                    DATE_FORMAT.format(operation.getDate()),
                    escape(operation.getDescription()),
                    number(operation.getAmount()),
                    escape(labels(operation)),
                    number(balance)
                );
            }
            printer.printRecord("", OPENING_BALANCE, "", "", number(statement.openingBalance()));
            printer.printRecord("", CLOSING_BALANCE, "", "", number(statement.closingBalance()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toString();
    }

    /**
     * @return the filename of the export: {@code statement-<accountId>-<YYYY-MM>.csv}.
     */
    public String filename(StatementDTO statement) {
        return "statement-" + statement.account().id() + "-" + statement.month() + ".csv";
    }

    /**
     * Prefixes text cells that a spreadsheet would evaluate as a formula with {@code '}.
     */
    static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return value;
        }
        char first = value.charAt(0);
        return first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r' ? "'" + value : value;
    }

    private static String number(BigDecimal value) {
        return StatementService.scale(value).toPlainString();
    }

    private static String labels(Operation operation) {
        return operation.getLabels() == null
            ? ""
            : operation.getLabels().stream().map(Label::getLabel).sorted(Comparator.naturalOrder()).collect(Collectors.joining("|"));
    }
}
