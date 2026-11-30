package io.github.jhipster.sample.web.rest;

import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.service.AccountOwnershipService;
import io.github.jhipster.sample.service.OperationCsvImportService;
import io.github.jhipster.sample.service.StatementCsvExporter;
import io.github.jhipster.sample.service.StatementService;
import io.github.jhipster.sample.service.dto.ImportConfirmRequestDTO;
import io.github.jhipster.sample.service.dto.ImportPreviewDTO;
import io.github.jhipster.sample.service.dto.ImportResultDTO;
import io.github.jhipster.sample.service.dto.StatementDTO;
import io.github.jhipster.sample.web.rest.errors.BadRequestAlertException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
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
 * <p>
 * Owner-scoped: users only see and change their own accounts, admins see all. For non-admins another user's (or a
 * missing) account is 404, so ids of other users cannot be discovered.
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

    private final UserRepository userRepository;

    private final AccountOwnershipService accountOwnershipService;

    private final StatementService statementService;

    private final StatementCsvExporter statementCsvExporter;

    private final OperationCsvImportService operationCsvImportService;

    public BankAccountResource(
        BankAccountRepository bankAccountRepository,
        UserRepository userRepository,
        AccountOwnershipService accountOwnershipService,
        StatementService statementService,
        StatementCsvExporter statementCsvExporter,
        OperationCsvImportService operationCsvImportService
    ) {
        this.bankAccountRepository = bankAccountRepository;
        this.userRepository = userRepository;
        this.accountOwnershipService = accountOwnershipService;
        this.statementService = statementService;
        this.statementCsvExporter = statementCsvExporter;
        this.operationCsvImportService = operationCsvImportService;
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
        if (!accountOwnershipService.isAdmin()) {
            // users can only open accounts for themselves
            bankAccount.setUser(accountOwnershipService.currentLogin().flatMap(userRepository::findOneByLogin).orElse(null));
        }
        bankAccount = bankAccountRepository.save(bankAccount);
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

        BankAccount existingBankAccount = requireAccessibleBankAccount(id);
        if (!accountOwnershipService.isAdmin()) {
            // users cannot hand their account over to someone else
            bankAccount.setUser(existingBankAccount.getUser());
        }

        bankAccount = bankAccountRepository.save(bankAccount);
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

        requireAccessibleBankAccount(id);

        Optional<BankAccount> result = bankAccountRepository
            .findById(bankAccount.getId())
            .map(existingBankAccount -> {
                updateIfPresent(existingBankAccount::setName, bankAccount.getName());
                updateIfPresent(existingBankAccount::setBalance, bankAccount.getBalance());
                updateIfPresent(existingBankAccount::setOverdraftLimit, bankAccount.getOverdraftLimit());

                return existingBankAccount;
            })
            .map(bankAccountRepository::save);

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
        if (!accountOwnershipService.isAdmin()) {
            String login = accountOwnershipService.currentLogin().orElseThrow(AccountOwnershipService::accountNotFound);
            return eagerload
                ? bankAccountRepository.findAllWithEagerRelationshipsByUserLogin(login)
                : bankAccountRepository.findAllByUserLogin(login);
        }
        if (eagerload) {
            return bankAccountRepository.findAllWithEagerRelationships();
        } else {
            return bankAccountRepository.findAll();
        }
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
        Optional<BankAccount> bankAccount = accountOwnershipService.isAdmin()
            ? bankAccountRepository.findOneWithEagerRelationships(id)
            : accountOwnershipService
                  .currentLogin()
                  .flatMap(login -> bankAccountRepository.findOneWithEagerRelationshipsByIdAndUserLogin(id, login));
        return ResponseUtil.wrapOrNotFound(bankAccount);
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
        if (!accountOwnershipService.isAdmin()) {
            accountOwnershipService.requireAccessible(id);
        }
        bankAccountRepository.deleteById(id);
        return ResponseEntity.noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }

    /**
     * {@code GET  /bank-accounts/:id/statement?month=YYYY-MM} : the monthly statement of the "id" bankAccount.
     * Months are cut in UTC; a missing month means the current month.
     *
     * @param id the id of the bankAccount.
     * @param month the month, {@code YYYY-MM}.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the statement in body,
     * or with status {@code 400 (Bad Request)} ({@code invalidmonth}),
     * or with status {@code 404 (Not Found)} if the account is not the caller's.
     */
    @GetMapping("/{id}/statement")
    public ResponseEntity<StatementDTO> getStatement(
        @PathVariable("id") Long id,
        @RequestParam(name = "month", required = false) String month
    ) {
        LOG.debug("REST request to get the statement of BankAccount : {} for {}", id, month);
        return ResponseEntity.ok(statementService.statement(id, month));
    }

    /**
     * {@code GET  /bank-accounts/:id/statement/export?month=YYYY-MM} : the monthly statement as a CSV file.
     *
     * @param id the id of the bankAccount.
     * @param month the month, {@code YYYY-MM}.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the CSV attachment
     * {@code statement-<id>-<YYYY-MM>.csv}, or 400 / 404 as for the statement.
     */
    @GetMapping(value = "/{id}/statement/export", produces = { "text/csv", MediaType.ALL_VALUE })
    public ResponseEntity<byte[]> exportStatement(
        @PathVariable("id") Long id,
        @RequestParam(name = "month", required = false) String month
    ) {
        LOG.debug("REST request to export the statement of BankAccount : {} for {}", id, month);
        StatementDTO statement = statementService.statement(id, month);
        byte[] csv = statementCsvExporter.export(statement).getBytes(StandardCharsets.UTF_8);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(ContentDisposition.attachment().filename(statementCsvExporter.filename(statement)).build());
        return ResponseEntity.ok().headers(headers).body(csv);
    }

    /**
     * {@code POST  /bank-accounts/:id/operations/import/preview} : validates a CSV file of operations. Nothing is stored.
     *
     * @param id the id of the bankAccount to import into.
     * @param file the CSV file (multipart field {@code file}).
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and every row with its status (VALID, DUPLICATE, ERROR),
     * or with status {@code 400 (Bad Request)} if the file cannot be read,
     * or with status {@code 404 (Not Found)} if the account is not the caller's.
     */
    @PostMapping(value = "/{id}/operations/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportPreviewDTO> previewImport(@PathVariable("id") Long id, @RequestParam("file") MultipartFile file) {
        LOG.debug("REST request to preview a CSV import into BankAccount : {}", id);
        return ResponseEntity.ok(operationCsvImportService.preview(id, file));
    }

    /**
     * {@code POST  /bank-accounts/:id/operations/import/confirm} : imports previewed rows, all or nothing.
     *
     * @param id the id of the bankAccount to import into.
     * @param request the rows and whether duplicates are included.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and the number of imported and skipped rows,
     * or with status {@code 400 (Bad Request)} if a row is invalid or breaches the overdraft limit,
     * or with status {@code 404 (Not Found)} if the account is not the caller's.
     */
    @PostMapping("/{id}/operations/import/confirm")
    public ResponseEntity<ImportResultDTO> confirmImport(@PathVariable("id") Long id, @Valid @RequestBody ImportConfirmRequestDTO request) {
        LOG.debug("REST request to confirm a CSV import of {} rows into BankAccount : {}", request.rows().size(), id);
        ImportResultDTO result = operationCsvImportService.confirm(id, request);
        return ResponseEntity.status(HttpStatus.CREATED)
            .headers(
                HeaderUtil.createAlert(applicationName, applicationName + ".operationImport.imported", String.valueOf(result.imported()))
            )
            .body(result);
    }

    /**
     * Admins keep the generated behaviour (400 {@code idnotfound} for a missing id); for other callers a missing or
     * foreign account is 404 {@code accountnotfound}.
     */
    private BankAccount requireAccessibleBankAccount(Long id) {
        if (accountOwnershipService.isAdmin() && !bankAccountRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }
        return accountOwnershipService.requireAccessible(id);
    }

    private <T> void updateIfPresent(Consumer<T> setter, T value) {
        if (value != null) {
            setter.accept(value);
        }
    }
}
