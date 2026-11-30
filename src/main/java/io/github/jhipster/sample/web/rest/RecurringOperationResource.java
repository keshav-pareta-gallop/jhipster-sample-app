package io.github.jhipster.sample.web.rest;

import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.repository.RecurringOperationRepository;
import io.github.jhipster.sample.service.RecurringOperationService;
import io.github.jhipster.sample.web.rest.errors.BadRequestAlertException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.PaginationUtil;
import tech.jhipster.web.util.ResponseUtil;

/**
 * REST controller for managing {@link io.github.jhipster.sample.domain.RecurringOperation}.
 * Business rules and ownership live in {@link RecurringOperationService}.
 */
@RestController
@RequestMapping("/api/recurring-operations")
public class RecurringOperationResource {

    private static final Logger LOG = LoggerFactory.getLogger(RecurringOperationResource.class);

    private static final String ENTITY_NAME = "recurringOperation";

    @Value("${jhipster.clientApp.name:jhipsterSampleApplication}")
    private String applicationName;

    private final RecurringOperationRepository recurringOperationRepository;

    private final RecurringOperationService recurringOperationService;

    public RecurringOperationResource(
        RecurringOperationRepository recurringOperationRepository,
        RecurringOperationService recurringOperationService
    ) {
        this.recurringOperationRepository = recurringOperationRepository;
        this.recurringOperationService = recurringOperationService;
    }

    /**
     * {@code POST  /recurring-operations} : Create a new recurringOperation.
     *
     * @param recurringOperation the recurringOperation to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new recurringOperation, or with status {@code 400 (Bad Request)} if it is invalid or already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public ResponseEntity<RecurringOperation> createRecurringOperation(@Valid @RequestBody RecurringOperation recurringOperation)
        throws URISyntaxException {
        LOG.debug("REST request to save RecurringOperation : {}", recurringOperation);
        if (recurringOperation.getId() != null) {
            throw new BadRequestAlertException("A new recurringOperation cannot already have an ID", ENTITY_NAME, "idexists");
        }
        recurringOperation = recurringOperationService.create(recurringOperation);
        return ResponseEntity.created(new URI("/api/recurring-operations/" + recurringOperation.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, recurringOperation.getId().toString()))
            .body(recurringOperation);
    }

    /**
     * {@code PUT  /recurring-operations/:id} : Updates an existing recurringOperation.
     *
     * @param id the id of the recurringOperation to save.
     * @param recurringOperation the recurringOperation to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated recurringOperation,
     * or with status {@code 400 (Bad Request)} if it is not valid, or {@code 404 (Not Found)} if it is not accessible.
     */
    @PutMapping("/{id}")
    public ResponseEntity<RecurringOperation> updateRecurringOperation(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody RecurringOperation recurringOperation
    ) {
        LOG.debug("REST request to update RecurringOperation : {}, {}", id, recurringOperation);
        checkId(id, recurringOperation);
        recurringOperation = recurringOperationService.update(recurringOperation);
        return ResponseEntity.ok()
            .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, recurringOperation.getId().toString()))
            .body(recurringOperation);
    }

    /**
     * {@code PATCH  /recurring-operations/:id} : Partial updates given fields of an existing recurringOperation, field will ignore if it is null
     *
     * @param id the id of the recurringOperation to save.
     * @param recurringOperation the recurringOperation to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated recurringOperation,
     * or with status {@code 400 (Bad Request)} if it is not valid, or {@code 404 (Not Found)} if it is not accessible.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<RecurringOperation> partialUpdateRecurringOperation(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody RecurringOperation recurringOperation
    ) {
        LOG.debug("REST request to partially update RecurringOperation : {}, {}", id, recurringOperation);
        checkId(id, recurringOperation);
        Optional<RecurringOperation> result = Optional.of(recurringOperationService.partialUpdate(recurringOperation));
        return ResponseUtil.wrapOrNotFound(
            result,
            HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, recurringOperation.getId().toString())
        );
    }

    /**
     * {@code GET  /recurring-operations} : get the recurringOperations visible to the current user.
     *
     * @param pageable the pagination information.
     * @param bankAccountId optional: only the schedules of this (accessible) bank account.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of recurringOperations in body.
     */
    @GetMapping("")
    public ResponseEntity<List<RecurringOperation>> getAllRecurringOperations(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        @RequestParam(name = "bankAccountId", required = false) Long bankAccountId
    ) {
        LOG.debug("REST request to get a page of RecurringOperations (bankAccountId={})", bankAccountId);
        Page<RecurringOperation> page = recurringOperationService.findAll(pageable, bankAccountId);
        HttpHeaders headers = PaginationUtil.generatePaginationHttpHeaders(ServletUriComponentsBuilder.fromCurrentRequest(), page);
        return ResponseEntity.ok().headers(headers).body(page.getContent());
    }

    /**
     * {@code GET  /recurring-operations/:id} : get the "id" recurringOperation.
     *
     * @param id the id of the recurringOperation to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the recurringOperation, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public ResponseEntity<RecurringOperation> getRecurringOperation(@PathVariable("id") Long id) {
        LOG.debug("REST request to get RecurringOperation : {}", id);
        return ResponseUtil.wrapOrNotFound(recurringOperationService.findOne(id));
    }

    /**
     * {@code DELETE  /recurring-operations/:id} : delete the "id" recurringOperation. Operations it posted are kept.
     *
     * @param id the id of the recurringOperation to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}, or {@code 404 (Not Found)}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRecurringOperation(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete RecurringOperation : {}", id);
        recurringOperationService.delete(id);
        return ResponseEntity.noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }

    private void checkId(Long id, RecurringOperation recurringOperation) {
        if (recurringOperation.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, recurringOperation.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }
        if (!recurringOperationRepository.existsById(id)) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }
    }
}
