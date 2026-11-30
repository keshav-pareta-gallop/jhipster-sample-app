package io.github.jhipster.sample.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.web.rest.errors.ErrorConstants;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests of the CSV endpoints of {@link BankAccountResource}: statement export, import preview and confirm.
 * <p>
 * Not {@code @Transactional}: confirm must commit (or roll back) for real so all-or-nothing is observable; created rows
 * are removed in {@link #cleanUp()}.
 */
@IntegrationTest
@AutoConfigureMockMvc
@WithMockUser(username = "user")
class OperationCsvResourceIT {

    private static final String PREVIEW = "/api/bank-accounts/{id}/operations/import/preview";
    private static final String CONFIRM = "/api/bank-accounts/{id}/operations/import/confirm";
    private static final String EXPORT = "/api/bank-accounts/{id}/statement.csv";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private Clock clock;

    private final List<Long> accountIds = new ArrayList<>();
    private final List<Long> labelIds = new ArrayList<>();

    private BankAccount account;
    private BankAccount others;
    private Label food;
    private Label salary;
    private LocalDate day;

    @BeforeEach
    void setUp() {
        User user = userRepository.findOneByLogin("user").orElseThrow();
        User admin = userRepository.findOneByLogin("admin").orElseThrow();
        account = account("csv-it", user, "100.00");
        others = account("csv-others", admin, "50.00");
        food = label("zz-csv-food");
        salary = label("zz-csv-salary");
        day = LocalDate.now(clock).minusDays(3);
        // Existing operation used for duplicate detection (saved directly, balance untouched on purpose).
        operationRepository.saveAndFlush(
            new Operation()
                .date(day.atStartOfDay(clock.getZone()).toInstant())
                .description("Rent")
                .amount(new BigDecimal("-40.00"))
                .bankAccount(account)
        );
    }

    @AfterEach
    void cleanUp() {
        List<Operation> created = operationRepository
            .findAll()
            .stream()
            .filter(o -> o.getBankAccount() != null && accountIds.contains(o.getBankAccount().getId()))
            .toList();
        operationRepository.deleteAll(created);
        operationRepository.flush();
        bankAccountRepository.deleteAllById(accountIds);
        labelRepository.deleteAllById(labelIds);
    }

    private BankAccount account(String name, User owner, String balance) {
        BankAccount saved = bankAccountRepository.saveAndFlush(
            new BankAccount().name(name).user(owner).balance(new BigDecimal(balance)).overdraftLimit(BigDecimal.ZERO)
        );
        accountIds.add(saved.getId());
        return saved;
    }

    private Label label(String name) {
        Label saved = labelRepository.saveAndFlush(new Label().label(name));
        labelIds.add(saved.getId());
        return saved;
    }

    private ResultActions preview(Long accountId, String csv) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "ops.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        return mvc.perform(multipart(PREVIEW, accountId).file(file));
    }

    private ResultActions confirm(Long accountId, List<Map<String, Object>> rows, boolean includeDuplicates) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("rows", rows);
        body.put("includeDuplicates", includeDuplicates);
        return mvc.perform(post(CONFIRM, accountId).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body)));
    }

    private static Map<String, Object> row(LocalDate date, String description, String amount, String... labels) {
        Map<String, Object> row = new HashMap<>();
        row.put("date", date == null ? null : date.toString());
        row.put("description", description);
        row.put("amount", amount == null ? null : new BigDecimal(amount));
        row.put("labels", List.of(labels));
        return row;
    }

    private List<Operation> operations(BankAccount bankAccount) {
        return operationRepository
            .findAll()
            .stream()
            .filter(o -> o.getBankAccount() != null && bankAccount.getId().equals(o.getBankAccount().getId()))
            .toList();
    }

    private BigDecimal balance(BankAccount bankAccount) {
        return bankAccountRepository.findById(bankAccount.getId()).orElseThrow().getBalance();
    }

    @Test
    void previewValidatesEveryRowFlagsDuplicatesAndSavesNothing() throws Exception {
        String csv =
            "date;description;amount;labels\n" +
            day +
            ";Groceries;-12.50;zz-csv-food\n" +
            day +
            ";Bad;12.345;zz-csv-unknown\n" +
            day +
            "; rent ;-40;\n" +
            LocalDate.now(clock).plusDays(2) +
            ";Future;5.00;\n" +
            day +
            ";Salary;200.00;zz-csv-salary|zz-csv-food\n";

        preview(account.getId(), csv)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rows", hasSize(5)))
            .andExpect(jsonPath("$.rows[0].line").value(2))
            .andExpect(jsonPath("$.rows[0].status").value("VALID"))
            .andExpect(jsonPath("$.rows[0].date").value(day.toString()))
            .andExpect(jsonPath("$.rows[0].amount").value(-12.5))
            .andExpect(jsonPath("$.rows[0].labels[0]").value("zz-csv-food"))
            .andExpect(jsonPath("$.rows[1].status").value("INVALID"))
            .andExpect(jsonPath("$.rows[1].errors", hasSize(2)))
            .andExpect(jsonPath("$.rows[1].errors", hasItem(containsString("2 decimals"))))
            .andExpect(jsonPath("$.rows[1].errors", hasItem(containsString("Unknown label 'zz-csv-unknown'"))))
            .andExpect(jsonPath("$.rows[2].status").value("DUPLICATE"))
            .andExpect(jsonPath("$.rows[2].errors[0]").value(containsString("existing operation")))
            .andExpect(jsonPath("$.rows[3].status").value("INVALID"))
            .andExpect(jsonPath("$.rows[3].errors[0]").value(containsString("future")))
            .andExpect(jsonPath("$.rows[4].status").value("VALID"))
            .andExpect(jsonPath("$.validCount").value(2))
            .andExpect(jsonPath("$.invalidCount").value(2))
            .andExpect(jsonPath("$.duplicateCount").value(1))
            .andExpect(jsonPath("$.resultingBalance").value(287.5));

        assertThat(operations(account)).hasSize(1);
        assertThat(balance(account)).isEqualByComparingTo("100.00");
    }

    @Test
    void previewAcceptsCommaSeparatedFileWithBom() throws Exception {
        preview(account.getId(), "﻿Date,Description,Amount,Labels\n" + day + ",\"Cafe, bar\",-3.5,\n")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.rows[0].status").value("VALID"))
            .andExpect(jsonPath("$.rows[0].description").value("Cafe, bar"));
    }

    @Test
    void previewRejectsUnreadableHeaderOrMissingFile() throws Exception {
        preview(account.getId(), day + ";Groceries;-12.50;\n")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(ErrorConstants.ERR_CSV_INVALID));
        mvc.perform(multipart(PREVIEW, account.getId())).andExpect(status().isBadRequest());
    }

    @Test
    void confirmSavesConfirmedRowsInDateOrderAndUpdatesBalance() throws Exception {
        LocalDate earlier = day.minusDays(1);
        confirm(
            account.getId(),
            List.of(
                row(day, "Salary", "200.00", "zz-csv-salary"),
                row(earlier, "Groceries", "-12.50", "zz-csv-food", "zz-csv-salary"),
                row(day, "rent", "-40.00")
            ),
            false
        )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.imported").value(2))
            .andExpect(jsonPath("$.skippedDuplicates").value(1))
            .andExpect(jsonPath("$.newBalance").value(287.5));

        assertThat(balance(account)).isEqualByComparingTo("287.50");
        List<Operation> saved = operationRepository
            .findAll()
            .stream()
            .filter(o -> o.getBankAccount() != null && account.getId().equals(o.getBankAccount().getId()))
            .filter(o -> !"Rent".equals(o.getDescription()))
            .toList();
        assertThat(saved).extracting(Operation::getDescription).containsExactlyInAnyOrder("Salary", "Groceries");
        Operation groceries = operationRepository
            .findOneWithEagerRelationships(
                saved
                    .stream()
                    .filter(o -> o.getDescription().equals("Groceries"))
                    .findFirst()
                    .orElseThrow()
                    .getId()
            )
            .orElseThrow();
        assertThat(groceries.getDate()).isEqualTo(earlier.atStartOfDay(clock.getZone()).toInstant());
        assertThat(groceries.getAmount()).isEqualByComparingTo("-12.50");
        assertThat(groceries.getLabels()).extracting(Label::getLabel).containsExactlyInAnyOrder("zz-csv-food", "zz-csv-salary");
    }

    @Test
    void confirmIncludesDuplicatesWhenAsked() throws Exception {
        confirm(account.getId(), List.of(row(day, "Rent", "-40.00")), true)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.imported").value(1))
            .andExpect(jsonPath("$.skippedDuplicates").value(0))
            .andExpect(jsonPath("$.newBalance").value(60.0));
    }

    @Test
    void confirmWithoutOptionalFieldsSkipsDuplicates() throws Exception {
        String body =
            "{\"rows\":[{\"date\":\"" +
            day +
            "\",\"description\":\"Rent\",\"amount\":-40.00}," +
            "{\"date\":\"" +
            day +
            "\",\"description\":\"Coffee\",\"amount\":-2.50}]}";
        mvc.perform(post(CONFIRM, account.getId()).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.imported").value(1))
            .andExpect(jsonPath("$.skippedDuplicates").value(1))
            .andExpect(jsonPath("$.newBalance").value(97.5));
    }

    @Test
    void confirmWithAnInvalidRowSavesNothing() throws Exception {
        confirm(account.getId(), List.of(row(day, "Groceries", "-12.50"), row(day, "Zero", "0")), false)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(ErrorConstants.ERR_CSV_INVALID))
            .andExpect(jsonPath("$.detail").value(containsString("Row 2")));
        assertThat(operations(account)).hasSize(1);
        assertThat(balance(account)).isEqualByComparingTo("100.00");
    }

    @Test
    void confirmBreachingOverdraftRollsEverythingBack() throws Exception {
        // In date order: +50 (150), -120 (30), -60 (-30 < 0) → the third posting fails and the first two are rolled back.
        confirm(
            account.getId(),
            List.of(
                row(day, "Late debit", "-60.00"),
                row(day.minusDays(2), "Credit", "50.00"),
                row(day.minusDays(1), "Big debit", "-120.00")
            ),
            false
        )
            .andExpect(status().isUnprocessableContent())
            .andExpect(jsonPath("$.message").value(ErrorConstants.ERR_INSUFFICIENT_FUNDS));
        assertThat(operations(account)).hasSize(1);
        assertThat(balance(account)).isEqualByComparingTo("100.00");
    }

    @Test
    void anotherUsersAccountIsNotFound() throws Exception {
        preview(others.getId(), "date;description;amount;labels\n" + day + ";x;1.00;\n").andExpect(status().isNotFound());
        confirm(others.getId(), List.of(row(day, "x", "1.00")), false).andExpect(status().isNotFound());
        mvc.perform(get(EXPORT, others.getId()).param("month", "2024-03")).andExpect(status().isNotFound());
        assertThat(operations(others)).isEmpty();
        assertThat(balance(others)).isEqualByComparingTo("50.00");
    }

    @Test
    @WithMockUser(username = "admin", authorities = { AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER })
    void adminMayImportIntoAnyAccount() throws Exception {
        confirm(account.getId(), List.of(row(day, "Admin import", "1.00")), false).andExpect(status().isCreated());
        assertThat(balance(account)).isEqualByComparingTo("101.00");
    }

    @Test
    void exportReturnsTheMonthOperationsAsCsv() throws Exception {
        save("2024-02-29T23:59:59", "february", "-1.00");
        save("2024-03-01T00:00:00", "Salary; March", "2500", salary, food);
        save("2024-03-15T12:30:00", "Groceries", "-45.10", food);
        save("2024-04-01T00:00:00", "april", "-1.00");

        mvc.perform(get(EXPORT, account.getId()).param("month", "2024-03"))
            .andExpect(status().isOk())
            .andExpect(content().contentType("text/csv;charset=UTF-8"))
            .andExpect(header().string("Content-Disposition", containsString("attachment")))
            .andExpect(header().string("Content-Disposition", containsString("statement-" + account.getId() + "-2024-03.csv")))
            .andExpect(
                content().string(
                    "date;description;amount;labels\n" +
                        "2024-03-01;\"Salary; March\";2500.00;zz-csv-food|zz-csv-salary\n" +
                        "2024-03-15;Groceries;-45.10;zz-csv-food\n"
                )
            );
    }

    @Test
    void exportOfAnEmptyMonthHasOnlyTheHeaderAndBadMonthIsRejected() throws Exception {
        mvc.perform(get(EXPORT, account.getId()).param("month", "2001-01"))
            .andExpect(status().isOk())
            .andExpect(content().string("date;description;amount;labels\n"));
        mvc.perform(get(EXPORT, account.getId()).param("month", "2024-3"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value(ErrorConstants.ERR_INVALID_MONTH));
    }

    @Test
    void exportedCsvCanBeReimported() throws Exception {
        save(day.atTime(9, 0).toString(), "Round trip", "-7.25", food);
        String csv = mvc
            .perform(get(EXPORT, account.getId()).param("month", day.toString().substring(0, 7)))
            .andReturn()
            .getResponse()
            .getContentAsString();
        preview(account.getId(), csv)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.invalidCount").value(0))
            .andExpect(jsonPath("$.rows[?(@.description == 'Round trip')].status").value(hasItem("DUPLICATE")));
    }

    @Test
    @io.github.jhipster.sample.web.rest.WithUnauthenticatedMockUser
    void unauthenticatedIsRejected() throws Exception {
        preview(account.getId(), "date;description;amount;labels\n").andExpect(status().isUnauthorized());
        mvc.perform(get(EXPORT, account.getId()).param("month", "2024-03")).andExpect(status().isUnauthorized());
    }

    private void save(String localDateTime, String description, String amount, Label... labels) {
        Instant date = LocalDateTime.parse(localDateTime).atZone(clock.getZone()).toInstant();
        operationRepository.saveAndFlush(
            new Operation()
                .date(date)
                .description(description)
                .amount(new BigDecimal(amount))
                .bankAccount(account)
                .labels(new HashSet<>(Set.of(labels)))
        );
    }
}
