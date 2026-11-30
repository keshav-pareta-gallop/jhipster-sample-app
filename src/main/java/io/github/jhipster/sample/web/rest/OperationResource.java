package io.github.jhipster.sample.web.rest;

import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.service.AccountOwnershipService;
import io.github.jhipster.sample.service.OperationPostingService;
import io.github.jhipster.sample.web.rest.errors.BadRequestAlertException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.PaginationUtil;
import tech.jhipster.web.util.ResponseUtil;

/**
 * REST controller for managing {@link io.github.jhipster.sample.domain.Operation}.
 * <p>
 * Reads are scoped to operations on the caller's bank accounts (admins see all). Every write goes through
 * {@link OperationPostingService}, which keeps the account balance and enforces the overdraft limit.
 * Non-admins get 404 for another user's (or a missing) operation or account.
 */
@RestController
@RequestMapping("/api/operations")
@Transactional(rollbackFor = Exception.class)
public class OperationResource {

    private static final Logger LOG = LoggerFactory.getLogger(OperationResource.class);

    private static final String ENTITY_NAME = "operation";

    @Value("${jhipster.clientApp.name:jhipsterSampleApplication}")
    private String applicationName;

    private final OperationRepository operationRepository;

    private final OperationPostingService operationPostingService;

    private final AccountOwnershipService accountOwnershipService;

    public OperationResource(
        OperationRepository operationRepository,
        OperationPostingService operationPostingService,
        AccountOwnershipService accountOwnershipService
    ) {
        this.operationRepository = operationRepository;
        this.operationPostingService = operationPostingService;
        this.accountOwnershipService = accountOwnershipService;
    }

    /**
     * {@code POST  /operations} : Create a new operation.
     *
     * @param operation the operation to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new operation, or with status {@code 400 (Bad Request)} if the operation already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public ResponseEntity<Operation> createOperation(@Valid @RequestBody Operation operation) throws URISyntaxException {
        LOG.debug("REST request to save Operation : {}", operation);
        if (operation.getId() != null) {
            throw new BadRequestAlertException("A new operation cannot already have an ID", ENTITY_NAME, "idexists");
        }
        requireAccessibleAccount(operation);
        operation = operationPostingService.post(operation);
        return ResponseEntity.created(new URI("/api/operations/" + operation.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, operation.getId().toString()))
            .body(operation);
    }

    /**
     * {@code PUT  /operations/:id} : Updates an existing operation.
     *
     * @param id the id of the operation to save.
     * @param operation the operation to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated operation,
     * or with status {@code 400 (Bad Request)} if the operation is not valid,
     * or with status {@code 500 (Internal Server Error)} if the operation couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public ResponseEntity<Operation> updateOperation(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody Operation operation
    ) throws URISyntaxException {
        LOG.debug("REST request to update Operation : {}, {}", id, operation);
        if (operation.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, operation.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        Operation existingOperation = requireAccessibleOperation(id);
        requireAccessibleAccount(operation);

        operation = operationPostingService.update(existingOperation, operation);
        return ResponseEntity.ok()
            .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, operation.getId().toString()))
            .body(operation);
    }

    /**
     * {@code PATCH  /operations/:id} : Partial updates given fields of an existing operation, field will ignore if it is null
     *
     * @param id the id of the operation to save.
     * @param operation the operation to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated operation,
     * or with status {@code 400 (Bad Request)} if the operation is not valid,
     * or with status {@code 404 (Not Found)} if the operation is not found,
     * or with status {@code 500 (Internal Server Error)} if the operation couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<Operation> partialUpdateOperation(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody Operation operation
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update Operation : {}, {}", id, operation);
        if (operation.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, operation.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        Operation existingOperation = requireAccessibleOperation(id);

        Optional<Operation> result = Optional.of(existingOperation)
            .map(existing -> {
                // the wanted state: the current values, overridden by the fields present in the patch
                Operation desired = new Operation()
                    .date(existing.getDate())
                    .description(existing.getDescription())
                    .amount(existing.getAmount())
                    .bankAccount(existing.getBankAccount())
                    .labels(existing.getLabels());
                updateIfPresent(desired::setDate, operation.getDate());
                updateIfPresent(desired::setDescription, operation.getDescription());
                updateIfPresent(desired::setAmount, operation.getAmount());

                return desired;
            })
            .map(desired -> operationPostingService.update(existingOperation, desired));

        return ResponseUtil.wrapOrNotFound(
            result,
            HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, operation.getId().toString())
        );
    }

    /**
     * {@code GET  /operations} : get all the Operations.
     *
     * @param pageable the pagination information.
     * @param eagerload flag to eager load entities from relationships (This is applicable for many-to-many).
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Operations in body.
     */
    @GetMapping("")
    public ResponseEntity<List<Operation>> getAllOperations(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        @RequestParam(name = "eagerload", required = false, defaultValue = "true") boolean eagerload
    ) {
        LOG.debug("REST request to get a page of Operations");
        Page<Operation> page;
        if (accountOwnershipService.isAdmin()) {
            if (eagerload) {
                page = operationRepository.findAllWithEagerRelationships(pageable);
            } else {
                page = operationRepository.findAll(pageable);
            }
        } else {
            String login = currentLogin();
            if (eagerload) {
                page = operationRepository.findAllWithEagerRelationshipsByOwnerLogin(login, pageable);
            } else {
                page = operationRepository.findAllByOwnerLogin(login, pageable);
            }
        }
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return ResponseEntity.ok().headers(headers).body(page.getContent());
    }

    /**
     * {@code GET  /operations/:id} : get the "id" operation.
     *
     * @param id the id of the operation to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the operation, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public ResponseEntity<Operation> getOperation(@PathVariable("id") Long id) {
        LOG.debug("REST request to get Operation : {}", id);
        Optional<Operation> operation = accountOwnershipService.isAdmin()
            ? operationRepository.findOneWithEagerRelationships(id)
            : operationRepository.findOneWithEagerRelationshipsByIdAndOwnerLogin(id, currentLogin());
        return ResponseUtil.wrapOrNotFound(operation);
    }

    /**
     * {@code DELETE  /operations/:id} : delete the "id" operation.
     *
     * @param id the id of the operation to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteOperation(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete Operation : {}", id);
        if (accountOwnershipService.isAdmin()) {
            operationRepository.findById(id).ifPresent(operationPostingService::delete);
        } else {
            operationPostingService.delete(requireAccessibleOperation(id));
        }
        return ResponseEntity.noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }

    /**
     * Admins keep the generated behaviour (400 {@code idnotfound} for a missing id); for other callers a missing or
     * foreign operation is 404, so ids of other users cannot be discovered.
     */
    private Operation requireAccessibleOperation(Long id) {
        if (accountOwnershipService.isAdmin()) {
            return operationRepository
                .findById(id)
                .orElseThrow(() -> new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
        }
        return operationRepository
            .findOneWithToOneRelationshipsByIdAndOwnerLogin(id, currentLogin())
            .orElseThrow(AccountOwnershipService::accountNotFound);
    }

    private void requireAccessibleAccount(Operation operation) {
        if (operation.getBankAccount() != null) {
            operation.setBankAccount(accountOwnershipService.requireAccessible(operation.getBankAccount().getId()));
        }
    }

    private String currentLogin() {
        return accountOwnershipService.currentLogin().orElseThrow(AccountOwnershipService::accountNotFound);
    }

    private <T> void updateIfPresent(Consumer<T> setter, T value) {
        if (value != null) {
            setter.accept(value);
        }
    }
}
