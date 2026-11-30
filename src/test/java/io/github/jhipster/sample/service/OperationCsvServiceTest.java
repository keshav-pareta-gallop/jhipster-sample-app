package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.service.OperationCsvService.CsvRow;
import io.github.jhipster.sample.service.dto.ImportRowDTO;
import io.github.jhipster.sample.service.dto.ImportRowDTO.Status;
import io.github.jhipster.sample.web.rest.errors.ErrorConstants;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/**
 * Unit tests of CSV parsing and row validation in {@link OperationCsvService}. Time is pinned to 2024-03-15.
 */
class OperationCsvServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Europe/Paris");
    private static final Long ACCOUNT_ID = 7L;

    private OperationRepository operationRepository;
    private OperationCsvService service;

    @BeforeEach
    void setUp() {
        operationRepository = mock(OperationRepository.class);
        LabelRepository labelRepository = mock(LabelRepository.class);
        when(labelRepository.findAll()).thenReturn(List.of(new Label().id(1L).label("Food"), new Label().id(2L).label("Salary")));
        when(operationRepository.findDuplicateCandidates(any(), any(), any(), any())).thenReturn(List.of());
        Clock clock = Clock.fixed(LocalDate.of(2024, 3, 15).atTime(10, 0).atZone(ZONE).toInstant(), ZONE);
        service = new OperationCsvService(
            mock(OwnershipService.class),
            mock(StatementService.class),
            mock(OperationPostingService.class),
            operationRepository,
            labelRepository,
            clock
        );
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void parsesSemicolonFileWithBom() {
        List<CsvRow> rows = OperationCsvService.parse(bytes("﻿date;description;amount;labels\n2024-03-01;Salary;2500.00;Salary|Food\n"));
        assertThat(rows).containsExactly(new CsvRow(2, "2024-03-01", "Salary", "2500.00", List.of("Salary", "Food")));
    }

    @Test
    void parsesCommaFileWithCaseInsensitiveHeaderAndQuotes() {
        List<CsvRow> rows = OperationCsvService.parse(
            bytes("DATE,Description,Amount,LABELS\r\n2024-03-02,\"Rent, March\",-800,\n\n2024-03-03,Cafe,-3.5,Food\r\n")
        );
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).isEqualTo(new CsvRow(2, "2024-03-02", "Rent, March", "-800", List.of()));
        assertThat(rows.get(1).line()).isEqualTo(4);
        assertThat(rows.get(1).labels()).containsExactly("Food");
    }

    @Test
    void labelsColumnIsOptional() {
        List<CsvRow> rows = OperationCsvService.parse(bytes("date;description;amount\n2024-03-01;Cash;-20\n"));
        assertThat(rows).containsExactly(new CsvRow(2, "2024-03-01", "Cash", "-20", List.of()));
    }

    @Test
    void missingHeaderIsRejected() {
        assertThatThrownBy(() -> OperationCsvService.parse(bytes("2024-03-01;Salary;2500.00;\n")))
            .isInstanceOf(BankingRuleException.class)
            .extracting(e -> ((BankingRuleException) e).getErrorKey())
            .isEqualTo(ErrorConstants.ERR_CSV_INVALID);
    }

    @Test
    void emptyAndNonUtf8FilesAreRejected() {
        assertThatThrownBy(() -> OperationCsvService.parse(new byte[0])).isInstanceOf(BankingRuleException.class);
        assertThatThrownBy(() -> OperationCsvService.parse(new byte[] { 'd', 'a', 't', 'e', (byte) 0xC3, (byte) 0x28 })).isInstanceOf(
            BankingRuleException.class
        );
    }

    @Test
    void tooManyRowsOrTooLargeFileIsRejected() {
        StringBuilder csv = new StringBuilder("date;description;amount;labels\n");
        for (int i = 0; i <= OperationCsvService.MAX_ROWS; i++) {
            csv.append("2024-03-01;row ").append(i).append(";1.00;\n");
        }
        assertThatThrownBy(() -> OperationCsvService.parse(bytes(csv.toString())))
            .isInstanceOf(BankingRuleException.class)
            .hasMessageContaining("1000");
        assertThatThrownBy(() -> OperationCsvService.parse(new byte[OperationCsvService.MAX_BYTES + 1])).isInstanceOf(
            ResponseStatusException.class
        );
    }

    @Test
    void everyRowGetsAllItsErrors() {
        List<CsvRow> rows = OperationCsvService.parse(
            bytes(
                "date;description;amount;labels\n" +
                    "2024-03-01;Groceries;-45.10;Food\n" +
                    "03/01/2024;Bad date;-1.00;\n" +
                    "2024-03-16;Future;-1.00;\n" +
                    "2024-03-01;Zero;0;\n" +
                    "2024-03-01;Three decimals;12.345;\n" +
                    "2024-03-01;Unknown label;-5.00;Food|Travel\n" +
                    "nope;;abc;Travel\n"
            )
        );
        List<ImportRowDTO> result = service.validate(ACCOUNT_ID, rows);

        assertThat(result)
            .extracting(ImportRowDTO::status)
            .containsExactly(Status.VALID, Status.INVALID, Status.INVALID, Status.INVALID, Status.INVALID, Status.INVALID, Status.INVALID);
        assertThat(result.get(0).errors()).isEmpty();
        assertThat(result.get(0).amount()).isEqualByComparingTo("-45.10");
        assertThat(result.get(0).date()).isEqualTo(LocalDate.of(2024, 3, 1));
        assertThat(result.get(1).errors()).singleElement().asString().contains("Invalid date");
        assertThat(result.get(2).errors()).singleElement().asString().contains("future");
        assertThat(result.get(3).errors()).singleElement().asString().contains("zero");
        assertThat(result.get(4).errors()).singleElement().asString().contains("2 decimals");
        assertThat(result.get(5).errors()).singleElement().asString().contains("Unknown label 'Travel'");
        // Not fail-fast: date, description, amount and label errors are all reported for line 8.
        assertThat(result.get(6).line()).isEqualTo(8);
        assertThat(result.get(6).errors()).hasSize(4);
    }

    @Test
    void duplicateOfEarlierRowInFileIsFlagged() {
        List<CsvRow> rows = OperationCsvService.parse(
            bytes("date;description;amount;labels\n2024-03-01;Coffee;-2.50;\n2024-03-01;  coffee ;-2.5;\n2024-03-02;Coffee;-2.50;\n")
        );
        List<ImportRowDTO> result = service.validate(ACCOUNT_ID, rows);
        assertThat(result).extracting(ImportRowDTO::status).containsExactly(Status.VALID, Status.DUPLICATE, Status.VALID);
        assertThat(result.get(1).errors()).singleElement().asString().contains("line 2");
    }

    @Test
    void duplicateOfExistingOperationIsFlagged() {
        Instant from = LocalDate.of(2024, 3, 1).atStartOfDay(ZONE).toInstant();
        Instant to = LocalDate.of(2024, 3, 2).atStartOfDay(ZONE).toInstant();
        when(operationRepository.findDuplicateCandidates(eq(ACCOUNT_ID), eq(from), eq(to), any())).thenReturn(
            List.of(new Operation().description(" RENT ").amount(new BigDecimal("-800.00")))
        );
        List<CsvRow> rows = OperationCsvService.parse(bytes("date;description;amount;labels\n2024-03-01;rent;-800.00;\n"));
        List<ImportRowDTO> result = service.validate(ACCOUNT_ID, rows);
        assertThat(result.get(0).status()).isEqualTo(Status.DUPLICATE);
        assertThat(result.get(0).errors()).singleElement().asString().contains("existing operation");
    }
}
