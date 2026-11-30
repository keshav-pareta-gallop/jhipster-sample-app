package io.github.jhipster.sample.web.rest;

import io.github.jhipster.sample.domain.RecurringOperation;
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
 * <p>
 * Owner-scoped: users only see and change schedules on their own accounts (404 otherwise), admins see all.
 * {@code nextRunDate} is managed by the server.
 */
@RestController
@RequestMapping("/api/recurring-operations")
public class RecurringOperationResource {

    private static final Logger LOG = LoggerFactory.getLogger(RecurringOperationResource.class);

    private static final String ENTITY_NAME = RecurringOperationService.ENTITY_NAME;

    @Value("${jhipster.clientApp.name:jhipsterSampleApplication}")
    private String applicationName;

    private final RecurringOperationService recurringOperationService;

    public RecurringOperationResource(RecurringOperationService recurringOperationService) {
        this.recurringOperationService = recurringOperationService;
    }

    /**
     * {@code POST  /recurring-operations} : Create a new recurringOperation.
     *
     * @param recurringOperation the recurringOperation to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new recurringOperation,
     * or with status {@code 400 (Bad Request)} if it already has an ID or is not valid ({@code zeroamount}, {@code daterange}),
     * or with status {@code 404 (Not Found)} if the bank account is not the caller's.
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
     * or with status {@code 400 (Bad Request)} if the recurringOperation is not valid,
     * or with status {@code 404 (Not Found)} if it is not the caller's.
     */
    @PutMapping("/{id}")
    public ResponseEntity<RecurringOperation> updateRecurringOperation(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody RecurringOperation recurringOperation
    ) {
        LOG.debug("REST request to update RecurringOperation : {}, {}", id, recurringOperation);
        if (recurringOperation.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, recurringOperation.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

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
     * or with status {@code 400 (Bad Request)} if the recurringOperation is not valid,
     * or with status {@code 404 (Not Found)} if the recurringOperation is not found.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<RecurringOperation> partialUpdateRecurringOperation(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody RecurringOperation recurringOperation
    ) {
        LOG.debug("REST request to partially update RecurringOperation : {}, {}", id, recurringOperation);
        if (recurringOperation.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, recurringOperation.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        Optional<RecurringOperation> result = recurringOperationService.partialUpdate(recurringOperation);

        return ResponseUtil.wrapOrNotFound(
            result,
            HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, recurringOperation.getId().toString())
        );
    }

    /**
     * {@code GET  /recurring-operations} : get the recurringOperations of the caller's accounts (all for admins).
     *
     * @param pageable the pagination information.
     * @param eagerload flag to eager load entities from relationships (This is applicable for many-to-many).
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of recurringOperations in body.
     */
    @GetMapping("")
    public ResponseEntity<List<RecurringOperation>> getAllRecurringOperations(
        @org.springdoc.core.annotations.ParameterObject Pageable pageable,
        @RequestParam(name = "eagerload", required = false, defaultValue = "true") boolean eagerload
    ) {
        LOG.debug("REST request to get a page of RecurringOperations");
        Page<RecurringOperation> page = recurringOperationService.findAll(pageable, eagerload);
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
        Optional<RecurringOperation> recurringOperation = recurringOperationService.findOne(id);
        return ResponseUtil.wrapOrNotFound(recurringOperation);
    }

    /**
     * {@code DELETE  /recurring-operations/:id} : delete the "id" recurringOperation. Operations it generated are kept.
     *
     * @param id the id of the recurringOperation to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteRecurringOperation(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete RecurringOperation : {}", id);
        recurringOperationService.delete(id);
        return ResponseEntity.noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }
}
