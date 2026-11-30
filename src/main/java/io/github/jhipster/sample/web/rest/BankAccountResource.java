package io.github.jhipster.sample.web.rest;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.service.BankAccountService;
import io.github.jhipster.sample.service.BankingRuleException;
import io.github.jhipster.sample.service.OperationCsvService;
import io.github.jhipster.sample.service.StatementService;
import io.github.jhipster.sample.service.dto.ImportConfirmRequestDTO;
import io.github.jhipster.sample.service.dto.ImportPreviewDTO;
import io.github.jhipster.sample.service.dto.ImportResultDTO;
import io.github.jhipster.sample.service.dto.StatementDTO;
import io.github.jhipster.sample.web.rest.errors.BadRequestAlertException;
import io.github.jhipster.sample.web.rest.errors.ErrorConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.ResponseUtil;

/**
 * REST controller for managing {@link io.github.jhipster.sample.domain.BankAccount}.
 */
@RestController
@RequestMapping("/api/bank-accounts")
@Transactional(rollbackFor = Exception.class)
public class BankAccountResource {

    private static final Logger LOG = LoggerFactory.getLogger(BankAccountResource.class);

    private static final String ENTITY_NAME = "bankAccount";

    @Value("${jhipster.clientApp.name:jhipsterSampleApplication}")
    private String applicationName;

    private final BankAccountRepository bankAccountRepository;

    private final BankAccountService bankAccountService;

    private final StatementService statementService;

    private final OperationCsvService operationCsvService;

    public BankAccountResource(
        BankAccountRepository bankAccountRepository,
        BankAccountService bankAccountService,
        StatementService statementService,
        OperationCsvService operationCsvService
    ) {
        this.bankAccountRepository = bankAccountRepository;
        this.bankAccountService = bankAccountService;
        this.statementService = statementService;
        this.operationCsvService = operationCsvService;
    }

    /**
     * {@code POST  /bank-accounts} : Create a new bankAccount.
     *
     * @param bankAccount the bankAccount to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new bankAccount, or with status {@code 400 (Bad Request)} if the bankAccount already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public ResponseEntity<BankAccount> createBankAccount(@Valid @RequestBody BankAccount bankAccount) throws URISyntaxException {
        LOG.debug("REST request to save BankAccount : {}", bankAccount);
        if (bankAccount.getId() != null) {
            throw new BadRequestAlertException("A new bankAccount cannot already have an ID", ENTITY_NAME, "idexists");
        }
        bankAccount = bankAccountService.create(bankAccount);
        return ResponseEntity.created(new URI("/api/bank-accounts/" + bankAccount.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, bankAccount.getId().toString()))
            .body(bankAccount);
    }

    /**
     * {@code PUT  /bank-accounts/:id} : Updates an existing bankAccount.
     *
     * @param id the id of the bankAccount to save.
     * @param bankAccount the bankAccount to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated bankAccount,
     * or with status {@code 400 (Bad Request)} if the bankAccount is not valid,
     * or with status {@code 500 (Internal Server Error)} if the bankAccount couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public ResponseEntity<BankAccount> updateBankAccount(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody BankAccount bankAccount
    ) throws URISyntaxException {
        LOG.debug("REST request to update BankAccount : {}, {}", id, bankAccount);
        if (bankAccount.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, bankAccount.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        if (!bankAccountRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        bankAccount = bankAccountService.update(bankAccount);
        return ResponseEntity.ok()
            .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, bankAccount.getId().toString()))
            .body(bankAccount);
    }

    /**
     * {@code PATCH  /bank-accounts/:id} : Partial updates given fields of an existing bankAccount, field will ignore if it is null
     *
     * @param id the id of the bankAccount to save.
     * @param bankAccount the bankAccount to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated bankAccount,
     * or with status {@code 400 (Bad Request)} if the bankAccount is not valid,
     * or with status {@code 404 (Not Found)} if the bankAccount is not found,
     * or with status {@code 500 (Internal Server Error)} if the bankAccount couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<BankAccount> partialUpdateBankAccount(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody BankAccount bankAccount
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update BankAccount : {}, {}", id, bankAccount);
        if (bankAccount.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, bankAccount.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        if (!bankAccountRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        Optional<BankAccount> result = Optional.of(bankAccountService.partialUpdate(bankAccount));

        return ResponseUtil.wrapOrNotFound(
            result,
            HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, bankAccount.getId().toString())
        );
    }

    /**
     * {@code GET  /bank-accounts} : get all the Bank Accounts.
     *
     * @param eagerload flag to eager load entities from relationships (This is applicable for many-to-many).
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Bank Accounts in body.
     */
    @GetMapping("")
    public List<BankAccount> getAllBankAccounts(
        @RequestParam(name = "eagerload", required = false, defaultValue = "true") boolean eagerload
    ) {
        LOG.debug("REST request to get all BankAccounts");
        return bankAccountService.findAll(eagerload);
    }

    /**
     * {@code GET  /bank-accounts/:id} : get the "id" bankAccount.
     *
     * @param id the id of the bankAccount to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the bankAccount, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public ResponseEntity<BankAccount> getBankAccount(@PathVariable("id") Long id) {
        LOG.debug("REST request to get BankAccount : {}", id);
        Optional<BankAccount> bankAccount = bankAccountService.findOne(id);
        return ResponseUtil.wrapOrNotFound(bankAccount);
    }

    /**
     * {@code GET  /bank-accounts/:id/statement?month=YYYY-MM} : monthly statement of the "id" bankAccount.
     *
     * @param id the id of the bankAccount.
     * @param month the month, {@code YYYY-MM}.
     * @return {@code 200 (OK)} with the {@link StatementDTO}, {@code 400} on a missing/malformed month
     * ({@code error.invalidmonth}), {@code 404} when the account is not accessible.
     */
    @GetMapping("/{id}/statement")
    @Transactional(readOnly = true)
    public StatementDTO getStatement(@PathVariable("id") Long id, @RequestParam(name = "month", required = false) String month) {
        LOG.debug("REST request to get the statement of BankAccount {} for {}", id, month);
        return statementService.statement(id, StatementService.parseMonth(month));
    }

    /**
     * {@code GET  /bank-accounts/:id/statement.csv?month=YYYY-MM} : the month's operations as CSV
     * ({@code date;description;amount;labels}), downloadable as {@code statement-{id}-{YYYY-MM}.csv}.
     *
     * @return {@code 200 (OK)} {@code text/csv}, {@code 400} on a bad month, {@code 404} when the account is not accessible.
     */
    @GetMapping("/{id}/statement.csv")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> exportStatementCsv(
        @PathVariable("id") Long id,
        @RequestParam(name = "month", required = false) String month
    ) {
        LOG.debug("REST request to export the statement of BankAccount {} for {} as CSV", id, month);
        YearMonth yearMonth = StatementService.parseMonth(month);
        byte[] body = operationCsvService.exportStatement(id, yearMonth).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
            .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment()
                    .filename("statement-" + id + "-" + yearMonth + ".csv")
                    .build()
                    .toString()
            )
            .body(body);
    }

    /**
     * {@code POST  /bank-accounts/:id/operations/import/preview} : validates a CSV file (multipart {@code file}) against
     * the account. Nothing is saved.
     *
     * @return {@code 200 (OK)} with the {@link ImportPreviewDTO}, {@code 400} ({@code error.csvinvalid}) when the file
     * or its header cannot be read, {@code 413} when larger than 1 MB, {@code 404} when the account is not accessible.
     */
    @PostMapping(value = "/{id}/operations/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional(readOnly = true)
    public ImportPreviewDTO previewImport(
        @PathVariable("id") Long id,
        @RequestParam(name = "file", required = false) MultipartFile file,
        @RequestParam(name = "includeDuplicates", required = false, defaultValue = "false") boolean includeDuplicates
    ) {
        LOG.debug("REST request to preview a CSV import into BankAccount {}", id);
        if (file == null || file.isEmpty()) {
            throw new BankingRuleException(ErrorConstants.ERR_CSV_INVALID, "A non-empty CSV file is required");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new BankingRuleException(ErrorConstants.ERR_CSV_INVALID, "The CSV file could not be read");
        }
        return operationCsvService.preview(id, content, includeDuplicates);
    }

    /**
     * {@code POST  /bank-accounts/:id/operations/import/confirm} : re-validates the previewed rows and saves them,
     * all or nothing.
     *
     * @return {@code 201 (Created)} with the {@link ImportResultDTO}, {@code 400} ({@code error.csvinvalid}) when any
     * row is invalid, {@code 422} ({@code error.insufficientfunds}) on an overdraft breach, {@code 404} when the account
     * is not accessible.
     */
    @PostMapping("/{id}/operations/import/confirm")
    public ResponseEntity<ImportResultDTO> confirmImport(@PathVariable("id") Long id, @RequestBody ImportConfirmRequestDTO request) {
        LOG.debug("REST request to confirm a CSV import into BankAccount {}", id);
        ImportResultDTO result = operationCsvService.confirm(id, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    /**
     * {@code DELETE  /bank-accounts/:id} : delete the "id" bankAccount.
     *
     * @param id the id of the bankAccount to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBankAccount(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete BankAccount : {}", id);
        bankAccountService.delete(id);
        return ResponseEntity.noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }
}
