# Implementation Approach

**Recommended: follow the standard JHipster entity layout (domain, repository, REST resource, Angular entity module, Liquibase), plus a small `BudgetService` for the ownership and usage logic.**

**Why add a service when the existing entities don't have one:** `BankAccountResource`, `LabelResource` and `OperationResource` call their repositories directly, with no per-user filtering. Budget needs ownership checks and a usage calculation, and both need unit tests (AC6). `TechnicalStructureTest` (ArchUnit) already allows Web → Service → Persistence, so this adds no new architecture rules.

**Backend (`io.github.jhipster.sample`)**
- `domain/Budget.java`: same style as `BankAccount`: `@Cache(READ_WRITE)`, `sequenceGenerator`, fluent setters, `@ManyToOne(LAZY) Label label` and `@ManyToOne(LAZY) User user`, and `@JsonIgnoreProperties({"operations"})` on label. Register the cache region in `CacheConfiguration`.
- `repository/BudgetRepository.java`:
  - `findByUserIsCurrentUser()` (same SpEL pattern as `BankAccountRepository`)
  - eager `findAllWithToOneRelationships` and `findOneWithToOneRelationships` (fetch label + user)
  - `existsByUserIdAndLabelIdAndMonth[AndIdNot]`
- `OperationRepository` gets one JPQL aggregate:
  `select coalesce(sum(o.amount),0) from Operation o join o.labels l where l.id=:labelId and o.bankAccount.user.id=:userId and o.date >= :from and o.date < :to`
- `service/BudgetService.java` (`@Transactional`):
  - `save` / `update` / `partialUpdate` / `findAll` / `findOne` / `delete`, each scoped by `SecurityUtils.hasCurrentUserThisAuthority(ADMIN)`.
  - `usage(id)` returns `service/dto/BudgetUsageDTO {budgetId, label, month, limit, spent, remaining, percentUsed}`.
  - The usage math is a pure static method `BudgetUsageCalculator.compute(limit, spent)` so it can be unit-tested on its own.
- `web/rest/BudgetResource.java` at `/api/budgets`: POST, PUT `/{id}`, PATCH `/{id}`, GET list, GET `/{id}`, DELETE `/{id}`, GET `/{id}/usage`. Uses `HeaderUtil` alerts and `BadRequestAlertException`, same as the other resources.
- `/api/**` already requires login in `SecurityConfiguration`, so no filter-chain change is needed.

**Ownership model**
- On create, the server always sets `user` to the logged-in user. Any `user` value sent by the client is ignored.
- Admins see and manage every budget.
- A non-admin asking for someone else's budget (GET, PUT, PATCH, DELETE or usage) gets **404**, not 403, so the response doesn't reveal that the id exists.

**Usage calculation**
- Month window: `[YYYY-MM-01T00:00Z, next month 01T00:00Z)` in **UTC**, matching how `Operation.date` is stored (`Instant`; Hibernate is set to UTC in `application.yml`).
- `spent` = raw sum of `operation.amount` for the budget owner's bank accounts. All sample amounts are positive, so positive means spending.
- An operation with several labels counts in full toward each matching budget.
- `remaining = limit − spent`. It can go negative.
- `percentUsed = spent / limit × 100`, rounded HALF_UP to 2 decimals, and **not capped** at 100. The UI handles the over-100% display.

**Frontend (`src/main/webapp/app/entities/budget/`)**
- Same layout as `bank-account/`:
  - `budget.model.ts`, `budget.routes.ts`, `budget.test-samples.ts`
  - `service/budget.service.ts`, which adds `usage(id)`
  - `list/`, `detail/`, `update/` (with `budget-form.service.ts`), `delete/`
- Register the routes in `entities/entity.routes.ts`. Add the menu entry at `jhipster-needle-add-entity-to-menu` in `navbar.html`.
- Add i18n file `i18n/en/budget.json` and the `global.json` menu key.
- The list loads budgets, then calls `/usage` for each row (`forkJoin`). This is fine at personal-budget scale (a few dozen rows). A batch endpoint can come later if needed.

**Tests (AC6–9)**
- `BudgetUsageCalculatorTest` (unit): 0 spent, 80% boundary, exactly 100%, over 100%, no operations → 0.
- `BudgetResourceIT`:
  - CRUD
  - duplicate (user, label, month) → 400 `budgetexists`
  - user A cannot read, update, delete or get usage for user B's budget → 404
  - admin sees all
  - usage sums only matching label, month and owner, excluding other months, other labels and other users' operations
- Domain `BudgetTest`, `BudgetTestSamples` and `BudgetAsserts` following the existing pattern.
- Angular specs for the list (progress class thresholds), update and form-service, delete dialog, the service, and the route resolver.
- Cypress `entity/budget.cy.ts`:
  - create a budget
  - create an operation with that label in the same month via `cy.authenticatedRequest`
  - reload the list and check the spent amount and progress bar update
  - clean up in `afterEach`, same as `operation.cy.ts`
- A Gatling `BudgetGatlingTest` is optional and left out for now.
