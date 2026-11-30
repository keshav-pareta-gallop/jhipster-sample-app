package io.github.jhipster.sample.web.rest;

import io.github.jhipster.sample.domain.Budget;
import io.github.jhipster.sample.service.BudgetService;
import io.github.jhipster.sample.service.BudgetValidationException;
import io.github.jhipster.sample.service.dto.BudgetUsageDTO;
import io.github.jhipster.sample.web.rest.errors.BadRequestAlertException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.ResponseUtil;

/**
 * REST controller for managing {@link io.github.jhipster.sample.domain.Budget}.
 * <p>
 * A budget the caller does not own (and is not admin for) answers 404, exactly like a missing one.
 */
@RestController
@RequestMapping("/api/budgets")
public class BudgetResource {

    private static final Logger LOG = LoggerFactory.getLogger(BudgetResource.class);

    private static final String ENTITY_NAME = "budget";

    @Value("${jhipster.clientApp.name:jhipsterSampleApplication}")
    private String applicationName;

    private final BudgetService budgetService;

    public BudgetResource(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    /**
     * {@code POST  /budgets} : Create a new budget, owned by the current user.
     *
     * @param budget the budget to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new budget,
     * or with status {@code 400 (Bad Request)} if the budget already has an ID or one exists for the same label and month.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public ResponseEntity<Budget> createBudget(@Valid @RequestBody Budget budget) throws URISyntaxException {
        LOG.debug("REST request to save Budget : {}", budget);
        if (budget.getId() != null) {
            throw new BadRequestAlertException("A new budget cannot already have an ID", ENTITY_NAME, "idexists");
        }
        Budget result = withAlert(() -> budgetService.save(budget));
        return ResponseEntity.created(new URI("/api/budgets/" + result.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, result.getId().toString()))
            .body(result);
    }

    /**
     * {@code PUT  /budgets/:id} : Updates an existing budget.
     *
     * @param id the id of the budget to save.
     * @param budget the budget to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated budget,
     * or with status {@code 400 (Bad Request)} if the budget is not valid,
     * or with status {@code 404 (Not Found)} if the budget is not found or not owned by the caller.
     */
    @PutMapping("/{id}")
    public ResponseEntity<Budget> updateBudget(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody Budget budget
    ) {
        LOG.debug("REST request to update Budget : {}, {}", id, budget);
        checkId(id, budget);
        Optional<Budget> result = withAlert(() -> budgetService.update(budget));
        return ResponseUtil.wrapOrNotFound(result, HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, id.toString()));
    }

    /**
     * {@code PATCH  /budgets/:id} : Partial updates given fields of an existing budget, field will ignore if it is null
     *
     * @param id the id of the budget to save.
     * @param budget the budget to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated budget,
     * or with status {@code 400 (Bad Request)} if the budget is not valid,
     * or with status {@code 404 (Not Found)} if the budget is not found or not owned by the caller.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<Budget> partialUpdateBudget(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody Budget budget
    ) {
        LOG.debug("REST request to partially update Budget : {}, {}", id, budget);
        checkId(id, budget);
        Optional<Budget> result = withAlert(() -> budgetService.partialUpdate(budget));
        return ResponseUtil.wrapOrNotFound(result, HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, id.toString()));
    }

    /**
     * {@code GET  /budgets} : get the caller's budgets, or all budgets for an admin.
     *
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of budgets in body.
     */
    @GetMapping("")
    public List<Budget> getAllBudgets() {
        LOG.debug("REST request to get all Budgets");
        return budgetService.findAll();
    }

    /**
     * {@code GET  /budgets/:id} : get the "id" budget.
     *
     * @param id the id of the budget to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the budget, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public ResponseEntity<Budget> getBudget(@PathVariable("id") Long id) {
        LOG.debug("REST request to get Budget : {}", id);
        return ResponseUtil.wrapOrNotFound(budgetService.findOne(id));
    }

    /**
     * {@code GET  /budgets/:id/usage} : get how much of the "id" budget has been spent.
     *
     * @param id the id of the budget.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the usage, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}/usage")
    public ResponseEntity<BudgetUsageDTO> getBudgetUsage(@PathVariable("id") Long id) {
        LOG.debug("REST request to get usage of Budget : {}", id);
        return ResponseUtil.wrapOrNotFound(budgetService.usage(id));
    }

    /**
     * {@code DELETE  /budgets/:id} : delete the "id" budget.
     *
     * @param id the id of the budget to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}, or with status {@code 404 (Not Found)}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBudget(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete Budget : {}", id);
        if (!budgetService.delete(id)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }

    private static void checkId(Long id, Budget budget) {
        if (budget.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, budget.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }
    }

    private static <T> T withAlert(Supplier<T> action) {
        try {
            return action.get();
        } catch (BudgetValidationException e) {
            throw new BadRequestAlertException(e.getMessage(), ENTITY_NAME, e.getErrorKey());
        }
    }
}
