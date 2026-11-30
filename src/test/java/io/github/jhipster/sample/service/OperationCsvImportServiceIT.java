package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.service.dto.ImportConfirmRequestDTO;
import io.github.jhipster.sample.service.dto.ImportFieldErrorDTO;
import io.github.jhipster.sample.service.dto.ImportPreviewDTO;
import io.github.jhipster.sample.service.dto.ImportResultDTO;
import io.github.jhipster.sample.service.dto.ImportRowDTO;
import io.github.jhipster.sample.service.dto.ImportRowInputDTO;
import io.github.jhipster.sample.service.dto.ImportRowStatus;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * Integration tests for {@link OperationCsvImportService}. Not {@code @Transactional}: a confirmed import commits or
 * rolls back for real.
 */
@IntegrationTest
@WithMockUser(username = "admin", authorities = "ROLE_ADMIN")
class OperationCsvImportServiceIT {

    private static final Instant FROM = Instant.parse("1970-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("3000-01-01T00:00:00Z");

    @Autowired
    private OperationCsvImportService importService;

    @Autowired
    private OperationPostingService operationPostingService;

    @Autowired
    private StatementService statementService;

    @Autowired
    private StatementCsvExporter statementCsvExporter;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private LabelRepository labelRepository;

    private BankAccount account;
    private Label groceries;
    private Label utilities;

    @BeforeEach
    void setUp() {
        account = bankAccountRepository.saveAndFlush(
            new BankAccount().name("Import IT").balance(new BigDecimal("100.00")).overdraftLimit(BigDecimal.ZERO)
        );
        groceries = labelRepository.saveAndFlush(new Label().label("csv-groceries"));
        utilities = labelRepository.saveAndFlush(new Label().label("csv-utilities"));
    }

    @AfterEach
    void cleanUp() {
        operationRepository.deleteAll(operationRepository.findAllByBankAccountIdAndDateRange(account.getId(), FROM, TO));
        bankAccountRepository.delete(account);
        labelRepository.deleteAll(List.of(groceries, utilities));
    }

    private static MockMultipartFile csv(String content) {
        return csv(content.getBytes(StandardCharsets.UTF_8));
    }

    private static MockMultipartFile csv(byte[] content) {
        return new MockMultipartFile("file", "operations.csv", "text/csv", content);
    }

    private List<Operation> operations() {
        return operationRepository.findAllByBankAccountIdAndDateRange(account.getId(), FROM, TO);
    }

    private BigDecimal balance() {
        return bankAccountRepository.findById(account.getId()).orElseThrow().getBalance();
    }

    private static List<ImportRowInputDTO> inputs(ImportPreviewDTO preview, ImportRowStatus... statuses) {
        List<ImportRowStatus> wanted = List.of(statuses);
        return preview
            .rows()
            .stream()
            .filter(row -> wanted.contains(row.status()))
            .map(row -> new ImportRowInputDTO(row.line(), row.date(), row.description(), row.amount(), row.labels()))
            .toList();
    }

    @Test
    void validRowsArePreviewedWithTheirLineNumbers() {
        ImportPreviewDTO preview = importService.preview(
            account.getId(),
            csv(
                """
                date,description,amount,labels
                2026-11-02,Bakery,-6.40,csv-groceries
                2026-11-05T10:15Z,Refund,19.99,
                2026-11-07T08:00:30Z,Water bill,-31.1,CSV-Utilities|csv-groceries
                """
            )
        );

        assertThat(preview.rows()).extracting(ImportRowDTO::line).containsExactly(2, 3, 4);
        assertThat(preview.rows()).extracting(ImportRowDTO::status).containsOnly(ImportRowStatus.VALID);
        assertThat(preview.validCount()).isEqualTo(3);
        assertThat(preview.duplicateCount()).isZero();
        assertThat(preview.errorCount()).isZero();
        assertThat(preview.rows().get(0)).satisfies(row -> {
            assertThat(row.date()).isEqualTo("2026-11-02");
            assertThat(row.description()).isEqualTo("Bakery");
            assertThat(row.amount()).isEqualTo("-6.40");
            assertThat(row.labels()).isEqualTo("csv-groceries");
            assertThat(row.errors()).isEmpty();
        });
    }

    @Test
    void semicolonDelimiterAndBomAreAccepted() {
        byte[] bom = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };
        byte[] body = "date;description;amount;labels\n2026-11-02;Bakery, fresh;-6.40;csv-groceries\n".getBytes(StandardCharsets.UTF_8);
        byte[] content = new byte[bom.length + body.length];
        System.arraycopy(bom, 0, content, 0, bom.length);
        System.arraycopy(body, 0, content, bom.length, body.length);

        ImportPreviewDTO preview = importService.preview(account.getId(), csv(content));

        assertThat(preview.rows())
            .singleElement()
            .satisfies(row -> {
                assertThat(row.status()).isEqualTo(ImportRowStatus.VALID);
                assertThat(row.description()).isEqualTo("Bakery, fresh");
            });
    }

    @Test
    void invalidFieldsAreReportedPerField() {
        String longDescription = "x".repeat(256);
        ImportPreviewDTO preview = importService.preview(
            account.getId(),
            csv(
                "date,description,amount,labels\n" +
                    "2026-13-01,Cinema,\"-12,00\",fun\n" +
                    ",Pharmacy,-8.00,\n" +
                    "2026-11-02," +
                    longDescription +
                    ",1.234,\n" +
                    "02/11/2026,Zero,0,\n" +
                    "2026-11-02,Text,abc,csv-groceries|nope\n"
            )
        );

        assertThat(preview.errorCount()).isEqualTo(5);
        assertThat(preview.rows().get(0).errors()).containsExactly(
            new ImportFieldErrorDTO("date", "invalid date, use yyyy-MM-dd or yyyy-MM-ddTHH:mm[:ss]Z"),
            new ImportFieldErrorDTO("amount", "use '.' as the decimal separator"),
            new ImportFieldErrorDTO("labels", "unknown 'fun'")
        );
        assertThat(preview.rows().get(1).errors()).containsExactly(new ImportFieldErrorDTO("date", "required"));
        assertThat(preview.rows().get(2).errors()).containsExactly(
            new ImportFieldErrorDTO("amount", "at most 2 decimals"),
            new ImportFieldErrorDTO("description", "at most 255 characters")
        );
        assertThat(preview.rows().get(3).errors()).containsExactly(
            new ImportFieldErrorDTO("date", "invalid date, use yyyy-MM-dd or yyyy-MM-ddTHH:mm[:ss]Z"),
            new ImportFieldErrorDTO("amount", "must not be zero")
        );
        assertThat(preview.rows().get(4).errors()).containsExactly(
            new ImportFieldErrorDTO("amount", "not a number"),
            new ImportFieldErrorDTO("labels", "unknown 'nope'")
        );
    }

    @Test
    void duplicatesOfExistingOperationsAndOfEarlierRowsAreFlagged() {
        Operation existing = operationPostingService.post(
            new Operation()
                .date(Instant.parse("2026-11-03T17:45:00Z"))
                .description("Supermarket")
                .amount(new BigDecimal("-84.20"))
                .bankAccount(account)
        );

        ImportPreviewDTO preview = importService.preview(
            account.getId(),
            csv(
                """
                date,description,amount,labels
                2026-11-03,  SUPERMARKET ,-84.2,
                2026-11-04,Bakery,-6.40,
                2026-11-04T12:00Z,bakery,-6.40,
                2026-11-04,Bakery,-6.41,
                """
            )
        );

        assertThat(preview.rows())
            .extracting(ImportRowDTO::status)
            .containsExactly(ImportRowStatus.DUPLICATE, ImportRowStatus.VALID, ImportRowStatus.DUPLICATE, ImportRowStatus.VALID);
        assertThat(preview.rows().get(0).duplicateOfOperationId()).isEqualTo(existing.getId());
        assertThat(preview.rows().get(2).duplicateOfLine()).isEqualTo(3);
        assertThat(preview.duplicateCount()).isEqualTo(2);
    }

    @Test
    void previewNeverWrites() {
        long before = operationRepository.count();

        importService.preview(account.getId(), csv("date,description,amount,labels\n2026-11-02,Bakery,-6.40,\n"));

        assertThat(operationRepository.count()).isEqualTo(before);
        assertThat(balance()).isEqualByComparingTo("100.00");
    }

    @Test
    void confirmImportsValidRowsAndSkipsDuplicatesUnlessIncluded() {
        operationPostingService.post(
            new Operation()
                .date(Instant.parse("2026-11-03T00:00:00Z"))
                .description("Supermarket")
                .amount(new BigDecimal("-10.00"))
                .bankAccount(account)
        );
        ImportPreviewDTO preview = importService.preview(
            account.getId(),
            csv(
                """
                date,description,amount,labels
                2026-11-03,Supermarket,-10.00,
                2026-11-04,Bakery,-6.40,csv-groceries
                2026-11-05,Refund,20.00,
                """
            )
        );
        List<ImportRowInputDTO> rows = inputs(preview, ImportRowStatus.VALID, ImportRowStatus.DUPLICATE);

        ImportResultDTO result = importService.confirm(account.getId(), new ImportConfirmRequestDTO(rows, false));

        assertThat(result.imported()).isEqualTo(2);
        assertThat(result.skipped()).isEqualTo(1);
        assertThat(operations()).hasSize(3);
        // 100 - 10 (existing) - 6.40 + 20
        assertThat(balance()).isEqualByComparingTo("103.60");
        Operation bakery = operationRepository
            .findAllWithLabelsByBankAccountIdAndDateRange(account.getId(), FROM, TO)
            .stream()
            .filter(o -> "Bakery".equals(o.getDescription()))
            .findFirst()
            .orElseThrow();
        assertThat(bakery.getDate()).isEqualTo(Instant.parse("2026-11-04T00:00:00Z"));
        assertThat(bakery.getLabels()).extracting(Label::getId).containsExactly(groceries.getId());
        assertThat(bakery.getImportHash()).hasSize(64);

        ImportResultDTO again = importService.confirm(
            account.getId(),
            new ImportConfirmRequestDTO(inputs(preview, ImportRowStatus.DUPLICATE), true)
        );
        assertThat(again.imported()).isEqualTo(1);
        assertThat(operations()).hasSize(4);
    }

    @Test
    void confirmRejectsATamperedErrorRowAndWritesNothing() {
        List<ImportRowInputDTO> rows = List.of(
            new ImportRowInputDTO(2, "2026-11-02", "Bakery", "-6.40", ""),
            new ImportRowInputDTO(3, "2026-11-03", "Cinema", "-12,00", "")
        );

        assertThatThrownBy(() -> importService.confirm(account.getId(), new ImportConfirmRequestDTO(rows, false))).isInstanceOfSatisfying(
            BusinessRuleException.class,
            e -> {
                assertThat(e.getErrorKey()).isEqualTo("invalidrows");
                assertThat(e.getDefaultMessage()).isEqualTo("Line 3 is not valid: amount: use '.' as the decimal separator");
            }
        );

        assertThat(operations()).isEmpty();
        assertThat(balance()).isEqualByComparingTo("100.00");
    }

    @Test
    void overdraftBreachRollsBackEveryRowAndNamesTheLine() {
        List<ImportRowInputDTO> rows = List.of(
            new ImportRowInputDTO(2, "2026-11-01", "One", "-40.00", ""),
            new ImportRowInputDTO(3, "2026-11-02", "Two", "-40.00", ""),
            new ImportRowInputDTO(4, "2026-11-03", "Three", "-40.00", "")
        );

        assertThatThrownBy(() -> importService.confirm(account.getId(), new ImportConfirmRequestDTO(rows, false))).isInstanceOfSatisfying(
            BusinessRuleException.class,
            e -> {
                assertThat(e.getErrorKey()).isEqualTo("insufficientfunds");
                assertThat(e.getDefaultMessage()).startsWith("Line 4: Operation would take balance of 'Import IT' to -20.00");
            }
        );

        assertThat(operations()).isEmpty();
        assertThat(balance()).isEqualByComparingTo("100.00");
    }

    @Test
    void confirmPostsInDateOrder() {
        bankAccountRepository.saveAndFlush(bankAccountRepository.findById(account.getId()).orElseThrow().balance(BigDecimal.ZERO));
        // in file order the debit would come first and breach the limit
        List<ImportRowInputDTO> rows = List.of(
            new ImportRowInputDTO(2, "2026-11-05", "Rent", "-50.00", ""),
            new ImportRowInputDTO(3, "2026-11-01", "Salary", "100.00", "")
        );

        ImportResultDTO result = importService.confirm(account.getId(), new ImportConfirmRequestDTO(rows, false));

        assertThat(result.imported()).isEqualTo(2);
        assertThat(balance()).isEqualByComparingTo("50.00");
    }

    @Test
    void unreadableFilesAreRejected() {
        assertInvalidFile(csv(""), "invalidfile");
        assertInvalidFile(csv("when,what,how much\n2026-11-02,Bakery,-6.40\n"), "invalidfile");
        assertInvalidFile(csv(new byte[] { 'd', 'a', 't', 'e', '\n', (byte) 0xC3, (byte) 0x28 }), "invalidfile");
        assertInvalidFile(new MockMultipartFile("file", "photo.png", "image/png", new byte[] { 1, 2, 3 }), "invalidfile");
        assertInvalidFile(csv(new byte[(int) OperationCsvImportService.MAX_FILE_SIZE + 1]), "invalidfile");
        assertInvalidFile(csv("date,description,amount,labels\n" + "2026-11-02,Bakery,-6.40,\n".repeat(5001)), "toomanyrows");
    }

    private void assertInvalidFile(MockMultipartFile file, String errorKey) {
        assertThatThrownBy(() -> importService.preview(account.getId(), file)).isInstanceOfSatisfying(BusinessRuleException.class, e ->
            assertThat(e.getErrorKey()).isEqualTo(errorKey)
        );
    }

    @Test
    void statementExportCanBeImportedBack() {
        operationPostingService.post(
            new Operation()
                .date(Instant.parse("2026-11-03T10:00:00Z"))
                .description("Supermarket")
                .amount(new BigDecimal("-10.00"))
                .bankAccount(account)
        );
        String exported = statementCsvExporter.export(statementService.statement(account.getId(), YearMonth.of(2026, 11).toString()));

        ImportPreviewDTO preview = importService.preview(account.getId(), csv(exported));

        // the summary rows are skipped, the exported operation is recognised as already there
        assertThat(preview.rows())
            .singleElement()
            .satisfies(row -> {
                assertThat(row.date()).isEqualTo("2026-11-03T10:00:00Z");
                assertThat(row.status()).isEqualTo(ImportRowStatus.DUPLICATE);
            });
    }
}
