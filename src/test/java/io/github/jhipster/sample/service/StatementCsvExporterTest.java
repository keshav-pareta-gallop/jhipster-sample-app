package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.service.dto.StatementAccountDTO;
import io.github.jhipster.sample.service.dto.StatementDTO;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link StatementCsvExporter}.
 */
class StatementCsvExporterTest {

    private final StatementCsvExporter exporter = new StatementCsvExporter();

    private static StatementDTO statement(List<Operation> operations) {
        return new StatementDTO(
            new StatementAccountDTO(1L, "Main"),
            "2026-11",
            new BigDecimal("1412.30"),
            new BigDecimal("1240.50"),
            new BigDecimal("3200.00"),
            new BigDecimal("-3371.80"),
            operations,
            List.of()
        );
    }

    @Test
    void writesHeaderRowsWithRunningBalanceAndSummaryRows() {
        List<Operation> operations = List.of(
            new Operation()
                .date(Instant.parse("2026-11-01T00:00:00Z"))
                .description("Rent")
                .amount(new BigDecimal("-950"))
                .labels(new HashSet<>(Set.of(new Label().label("housing")))),
            new Operation().date(Instant.parse("2026-11-28T08:30:15.123Z")).description("Salary").amount(new BigDecimal("3200.00"))
        );

        String csv = exporter.export(statement(operations));

        assertThat(csv.split("\r\n")).containsExactly(
            "date,description,amount,labels,balance",
            "2026-11-01T00:00:00Z,Rent,-950.00,housing,462.30",
            "2026-11-28T08:30:15Z,Salary,3200.00,,3662.30",
            // an empty first cell is quoted by Commons CSV
            "\"\",Opening balance,,,1412.30",
            "\"\",Closing balance,,,1240.50"
        );
        assertThat(exporter.filename(statement(operations))).isEqualTo("statement-1-2026-11.csv");
    }

    @Test
    void textCellsThatLookLikeFormulasAreEscapedButAmountsAreNot() {
        List<Operation> operations = List.of(
            new Operation()
                .date(Instant.parse("2026-11-02T00:00:00Z"))
                .description("=HYPERLINK(\"http://evil\")")
                .amount(new BigDecimal("-1.00"))
                .labels(new HashSet<>(Set.of(new Label().label("@risk")))),
            new Operation().date(Instant.parse("2026-11-03T00:00:00Z")).description("+cmd").amount(new BigDecimal("2.00")),
            new Operation().date(Instant.parse("2026-11-04T00:00:00Z")).description("-minus").amount(new BigDecimal("-3.00"))
        );

        String csv = exporter.export(statement(operations));

        assertThat(csv).contains("2026-11-02T00:00:00Z,\"'=HYPERLINK(\"\"http://evil\"\")\",-1.00,'@risk,1411.30");
        assertThat(csv).contains(",'+cmd,2.00,,");
        assertThat(csv).contains(",'-minus,-3.00,,");
    }

    @Test
    void escapeOnlyTouchesDangerousFirstCharacters() {
        assertThat(StatementCsvExporter.escape("=1+1")).isEqualTo("'=1+1");
        assertThat(StatementCsvExporter.escape("@SUM(A1)")).isEqualTo("'@SUM(A1)");
        assertThat(StatementCsvExporter.escape("\tTab")).isEqualTo("'\tTab");
        assertThat(StatementCsvExporter.escape("Groceries - weekly")).isEqualTo("Groceries - weekly");
        assertThat(StatementCsvExporter.escape("")).isEmpty();
        assertThat(StatementCsvExporter.escape(null)).isNull();
    }
}
