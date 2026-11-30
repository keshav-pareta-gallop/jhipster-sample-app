# Locked Decisions for Story 9baeb2ab-c64c-4ee9-ac10-a26b86a93579

## Implementation Approach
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

## Data Mapping
**Recommended: one new `budget` table that links to the existing `jhi_user` and `label` tables. No existing table changes.**

The project already has `jhi_user`, `label`, `bank_account`, `operation` and `rel_operation__label` (from the 2015 JHipster changelogs). `label` is shared by everyone: it has no owner. That makes Budget the place that ties a user to a label for a month.

```mermaid
erDiagram
    JHI_USER ||--o{ BUDGET : owns
    LABEL ||--o{ BUDGET : "budgeted by"
    JHI_USER ||--o{ BANK_ACCOUNT : owns
    BANK_ACCOUNT ||--o{ OPERATION : has
    OPERATION }o--o{ LABEL : "rel_operation__label"
    BUDGET {
        bigint id PK
        varchar month "YYYY-MM, length 7, not null"
        decimal limit_amount "precision 21,2, not null, gt 0"
        bigint label_id FK "not null"
        bigint user_id FK "not null"
    }
    JHI_USER {
        bigint id PK
        varchar login UK
    }
    LABEL {
        bigint id PK
        varchar label
    }
    BANK_ACCOUNT {
        bigint id PK
        bigint user_id FK
    }
    OPERATION {
        bigint id PK
        timestamp date
        decimal amount
        bigint bank_account_id FK
    }
```

| Target column | Type | Source / rule |
|---|---|---|
| `budget.id` | bigint PK | Shared `sequenceGenerator`, like the other entities |
| `budget.month` | varchar(7) | New. Stored as `YYYY-MM` text (sorts correctly, easy to compare, no timezone problems) |
| `budget.limit_amount` | decimal(21,2) | New. Same precision as `operation.amount` and `bank_account.balance`. Named `limit_amount` because `limit` is a reserved word in SQL |
| `budget.label_id` | bigint FK → `label.id` | Existing table, not null |
| `budget.user_id` | bigint FK → `jhi_user.id` | Existing table, not null. Set by the server from the logged-in user |
| constraint `ux_budget__user_label_month` | unique (`user_id`,`label_id`,`month`) | Enforces "one budget per user, label and month" in the database |

**Liquibase** (follows the existing two-file pattern):
- `20261130000000_added_entity_Budget.xml`: creates the table and adds the unique constraint. Optional `faker`-context CSV `fake-data/budget.csv` with 3–4 rows for the default `admin`/`user` accounts.
- `20261130000000_added_entity_constraints_Budget.xml`: foreign keys `fk_budget__label_id` and `fk_budget__user_id`.
- Both are included in `master.xml` at the jhipster needles. Also add `.jhipster/Budget.json` and the `entities` entry in `.yo-rc.json` so the JHipster metadata stays consistent.

**Usage is calculated, not stored.** There is no `spent` column. It is computed on each request from `operation` ⋈ `bank_account` ⋈ `rel_operation__label`. No legacy data needs migrating: this is a new feature.

## UI/UX
**Recommended: three standard JHipster entity screens (list, create/edit, delete dialog, plus the generated detail view), each copied from the `bank-account` pages. The only new visual element is a Bootstrap 5 progress bar on each list row. No new design system and no new shared components.**

There is no `DESIGN.md`. The locked UI framework is the app's existing Angular + Bootstrap 5 JHipster theme (`clientTheme: none`), so the screens reuse what is already in the codebase:
- `jhi-alert`, `jhi-alert-error`, `jhiSort`/`jhiSortBy`, `jhiTranslate` and `fa-icon`
- the `table table-striped` list pattern from `bank-account/list/bank-account.html`
- the `col-8` reactive form with `@let xRef` and `form-text text-danger` validation messages from `bank-account-update.html`
- the NgbModal delete dialog from `bank-account-delete-dialog`

**Navigation:** a new "Budget" item in the **Entities** dropdown (`navbar.html`, at the jhipster needle, icon `piggy-bank` or `asterisk`), route `/budget`.

**List (`/budget`)**
- Columns: Label · Month · Limit · Spent · Remaining · **Usage** (progress bar + %) · Owner (**admins only**) · actions (View / Edit / Delete).
- Progress bar colour, using Bootstrap utility classes:
  - `bg-success` under 80%
  - `bg-warning` (amber) from 80% to 100%
  - `bg-danger` (red) over 100%
- Width is capped at 100% so it stays on screen, but the text shows the real value (e.g. "112%").
- A negative remaining amount is shown in `text-danger`.
- Keeps the standard "Refresh list" button. Empty state uses `alert-warning` "No Budgets found".
- `data-cy` hooks for Cypress: `entityTable`, `budgetSpent`, `budgetProgress`.

**Create/Edit (`/budget/new`, `/budget/:id/edit`)**
- Fields:
  - Label (`form-select` filled from `LabelService.query()`)
  - Month (`<input type="month">`, defaults to the current month on create)
  - Limit (`number`, step 0.01)
- No owner field: the server sets it.
- Inline messages: required, month format, "Limit must be greater than 0". The server's duplicate error appears in `jhi-alert-error`.
- Save stays disabled while the form is invalid.

**Detail (`/budget/:id/view`):** the generated detail view plus a usage summary (limit / spent / remaining and the same progress bar).

**Delete:** the standard confirm modal, "Are you sure you want to delete Budget for *Groceries – 2026-11*?"

The prototype below shows the list with each threshold state, the form with validation, and the delete modal.
Artifacts: `artifacts/budgets_pages_prototype.html`

## Validation
**Recommended: check every rule in three places: Angular form, Bean Validation on the entity, and the database. The uniqueness rule also gets an explicit service check so the error message is clear.**

| Rule | Angular (form + message) | Server | DB |
|---|---|---|---|
| Label required | `Validators.required` → `entity.validation.required` | `@NotNull label` | `label_id NOT NULL` + FK |
| Month required, format `YYYY-MM` | `<input type="month">` + `Validators.pattern(/^\d{4}-(0[1-9]\|1[0-2])$/)` → `budget.validation.monthFormat` | `@NotNull @Pattern(regexp="^\\d{4}-(0[1-9]\|1[0-2])$")` | `varchar(7) NOT NULL` |
| Limit required, > 0 | `Validators.required`, `Validators.min(0.01)` → `entity.validation.required` / `budget.validation.limitPositive` ("Limit must be greater than 0") | `@NotNull @DecimalMin(value="0", inclusive=false) @Digits(integer=19, fraction=2)` | `decimal(21,2) NOT NULL` |
| One budget per user + label + month | Server error shown through `jhi-alert-error` ("A budget for this label and month already exists") | `BudgetService` checks `existsByUserIdAndLabelIdAndMonth[AndIdNot]` → `BadRequestAlertException(…, "budget", "budgetexists")` → 400 | `ux_budget__user_label_month` unique constraint as the safety net. Also map `DataIntegrityViolationException` to the same 400 for concurrent requests |
| Owner set by the server | No user field on the form | Any `user` in the body is ignored; current user is used on create, original owner kept on update | `user_id NOT NULL` |

**Edge cases and errors**
- POST with an id → 400 `idexists`.
- PUT/PATCH with missing or mismatched id → 400 `idnull` / `idinvalid` (same as the existing resources).
- Budget not found **or not owned by the user** → 404 on GET, PUT, PATCH, DELETE and `/usage`.
- Changing the label or month on edit runs the uniqueness check again (excluding the budget itself).
- A label that doesn't exist → 400 (FK / validation).
- Usage with no matching operations → `spent=0, remaining=limit, percentUsed=0`.
- Spending over the limit → `remaining` is negative and `percentUsed` is over 100 (not capped, not an error).
- Months in the past or future are allowed (planning ahead or reviewing history).
- Deleting a Label that has budgets fails on the FK. Leave this as it is (same as Operation today). Cascading deletes are out of scope.
