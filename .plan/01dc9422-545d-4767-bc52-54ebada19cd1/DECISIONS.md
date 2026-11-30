# Locked Decisions for Story 01dc9422-545d-4767-bc52-54ebada19cd1

## Implementation Approach
**Recommended: build `Budget` the same way JHipster builds entities, and put the ownership and usage logic in a thin `BudgetService`.**

**Backend (`io.github.jhipster.sample`)**
- `domain/Budget.java`: follows the `BankAccount` pattern (SEQUENCE `sequenceGenerator`, `@Cache READ_WRITE`, fluent setters, id-based equals). Fields: `month` (String `YYYY-MM`), `limitAmount` (BigDecimal 21,2), `@ManyToOne Label label` (required), `@ManyToOne User user` (required).
- `repository/BudgetRepository.java`:
  - `findByUserIsCurrentUser()` uses the same SpEL `?#{authentication.name}` query already in `BankAccountRepository`.
  - eager `left join fetch label, user` queries.
  - `existsByUserIdAndLabelIdAndMonth(..)` and a variant that excludes the current id.
  - a JPQL `sumSpent(userId, labelId, from, to)`: `select coalesce(sum(o.amount),0) from Operation o join o.labels l where l.id=:labelId and o.bankAccount.user.id=:userId and o.date >= :from and o.date < :to`.
- `service/BudgetService.java` (`@Transactional`): handles create, update, partial update, find, delete and usage.
  - **Ownership:** non-admins can only reach rows where `budget.user.login == current login`. If they don't own the budget, they get **404**, which avoids revealing that it exists. `ROLE_ADMIN` sees and can change every budget (`SecurityUtils.hasCurrentUserThisAuthority(ADMIN)`).
  - **Owner assignment:** on create and update the server always sets `user`. Non-admins get the current user and any `user` value in the request is ignored. An admin who leaves `user` empty becomes the owner.
  - **Usage:** month boundaries come from `YearMonth.parse(month)`, from the 1st at 00:00 **UTC** up to the 1st of the next month. The app already stores Instants in UTC (`HibernateTimeZoneIT`).
- `service/dto/BudgetUsageDTO` (record): `budgetId, label, month, limit, spent, remaining, percentUsed`. `remaining = limit − spent` and can be negative. `percentUsed = spent/limit×100` at scale 2 HALF_UP. There is no divide-by-zero risk because limit > 0.
- `web/rest/BudgetResource.java` at `/api/budgets`: POST, PUT/{id}, PATCH/{id}, GET (list), GET/{id}, DELETE/{id}, **GET/{id}/usage**. It uses the existing `HeaderUtil`/`ResponseUtil`/`BadRequestAlertException` conventions and delegates to `BudgetService`. `/api/**` is already authenticated by `SecurityConfiguration`, so no security config change is needed.
- **Spent definition:** the plain SUM of `operation.amount` for operations that carry the label, sit in a bank account owned by the budget's user, and are dated in that month. Operations without a bank account or owner are excluded. All seeded amounts are positive and `Operation` has no debit/credit flag, so we sum the raw amounts as the acceptance criteria say.

**Frontend (`src/main/webapp/app/entities/budget/`)**: a mirror of the `label`/`bank-account` modules:
- `budget.model.ts`, `budget.routes.ts`, `service/budget.service.ts` (plus `getUsage(id)`), `list/`, `detail/`, `update/` (with `budget-form.service.ts`), `delete/`, `budget.test-samples.ts`.
- Register the route in `entities/entity.routes.ts`.
- Add the menu entry at the `jhipster-needle-add-entity-to-menu` marker.
- Add `i18n/en/budget.json` and the `global.json` menu key.
- Register the entity in `.yo-rc.json` `entities` and `.jhipster/Budget.json`.

**Tests**
- `BudgetTest`/`BudgetTestSamples`/`BudgetAsserts`.
- `BudgetServiceTest` (unit, Mockito): usage math covering 0%, 80%, >100% and the month boundaries.
- `BudgetResourceIT`:
  - CRUD
  - duplicate → 400
  - user A can't GET, PUT or DELETE user B's budget → 404
  - admin sees all
  - usage sums only matching label, user and month
- Angular `.spec.ts` for the list, update, form service, service and delete dialog.
- Cypress `e2e/entity/budget.cy.ts`.
- Existing tests stay untouched apart from the navbar and menu additions.

**Out of scope:** Gatling simulation, faker CSV seed data for budgets (this keeps the existing e2e and IT data predictable), and a DTO/MapStruct layer (existing entities expose the domain objects directly).

## Data Mapping
**Recommended: add one new `budget` table that references the existing `label` and `jhi_user` tables. Existing tables don't change.**

Destination schema today (Liquibase): `jhi_user`, `jhi_authority`, `bank_account` (user_id FK), `label`, `operation` (bank_account_id FK), and `rel_operation__label`. Budget links to the existing `Label` entity by FK rather than storing free text. That keeps the usage query an exact id join on `rel_operation__label`, and renaming a label won't orphan its budgets.

```mermaid
erDiagram
    jhi_user ||--o{ budget : owns
    label ||--o{ budget : "budgeted by"
    jhi_user ||--o{ bank_account : owns
    bank_account ||--o{ operation : holds
    operation }o--o{ label : "rel_operation__label"
    budget {
        bigint id PK
        varchar month "YYYY-MM, length 7, not null"
        decimal limit_amount "precision 21,2, not null, gt 0"
        bigint label_id FK "not null"
        bigint user_id FK "not null"
    }
    label {
        bigint id PK
        varchar label
    }
    jhi_user {
        bigint id PK
        varchar login
    }
    bank_account {
        bigint id PK
        varchar name
        decimal balance
        bigint user_id FK
    }
    operation {
        bigint id PK
        timestamp date
        varchar description
        decimal amount
        bigint bank_account_id FK
    }
```

| Target column | Type | Rules | Source / notes |
|---|---|---|---|
| budget.id | bigint PK | from the shared `sequence_generator` | same as the other entities |
| budget.month | varchar(7) | not null, format `YYYY-MM` | the AC asks for a YYYY-MM string. It sorts correctly as text and is portable between H2 and Postgres |
| budget.limit_amount | decimal(21,2) | not null, > 0 | same precision as `operation.amount` and `bank_account.balance`. The column is named `limit_amount` because `limit` is a reserved SQL word |
| budget.label_id | bigint FK → label.id | not null | — |
| budget.user_id | bigint FK → jhi_user.id | not null | same pattern as `bank_account.user_id` |
| **unique** `ux_budget__user_label_month` | (user_id, label_id, month) | — | enforces one budget per user, label and month (AC1) |

**Liquibase**
- `changelog/<timestamp>_added_entity_Budget.xml`: createTable plus the unique constraint, with **no faker loadData**.
- `changelog/<timestamp>_added_entity_constraints_Budget.xml`: the two FKs. The label FK uses no cascade, so deleting a label that has budgets fails with a 4xx/5xx the same way it does for operations today.
- Both files are included in `master.xml` at the existing needles.

No legacy data needs migrating, because this is a new feature.

## UI/UX
**Recommended: build the Budgets screens from the standard JHipster entity screens, styled with the app's existing Bootstrap 5 + ng-bootstrap. No new design system is needed.**

There is no DESIGN.md. The app uses stock JHipster Bootstrap (`content/scss/_bootstrap-variables.scss`, `clientTheme: none`), so the screens reuse what is already there:
- `jhi-alert-error`, `jhi-alert`, `jhiTranslate`, `jhiSort`/`jhiSortBy` and `fa-icon`.
- the `btn-info`/`btn-primary`/`btn-danger btn-sm` action group.
- `form-control`/`form-select` with `small.form-text.text-danger` messages.
- the ng-bootstrap modal used by the existing `*-delete-dialog`.

**Screens**
1. **Menu:** Entities ▸ **Budget**, placed after Operation at the `jhipster-needle-add-entity-to-menu` marker.
2. **List (`/budget`):**
   - The heading has Refresh and "Create a new Budget" (`data-cy="entityCreateButton"`).
   - Table columns are ID, Label, Month, Limit, **Usage**, then User (admins only), then actions View / Edit / Delete.
   - The Usage cell shows a Bootstrap `.progress` bar. Below it is the text `spent / limit (xx.x%)`, and the remaining amount, or "over by" when spent exceeds the limit.
   - The list loads `/api/budgets` and then fetches `/api/budgets/{id}/usage` for every row at once with `forkJoin`.
   - Empty state: `alert-warning` "No Budgets found".
3. **Progress colours:**
   - `< 80%`: `bg-success` (green)
   - `80–100%`: `bg-warning` (amber)
   - `> 100%`: `bg-danger` (red)
   - The bar width is capped at 100%, and the label shows the real percent.
   - Each bar has `data-cy="budgetUsage"` and `role="progressbar"`/aria-valuenow for Cypress and accessibility.
4. **Create/Edit (`/budget/new`, `/budget/:id/edit`):**
   - The fields are Label (select from `/api/labels`), Month (`<input type="month">`) and Limit (number, step 0.01).
   - Messages appear inline once a field is touched or dirty: required, invalid month format, and limit must be greater than 0.
   - Save stays disabled while the form is invalid. A duplicate budget shows the server's `budgetexists` alert.
5. **Detail (`/budget/:id/view`):** the fields plus a larger usage panel (limit, spent, remaining, % and the bar).
6. **Delete:** the standard confirmation modal (`data-cy="entityConfirmDeleteButton"`).

**Cypress flow (AC8):**
1. Log in.
2. Create a bank account owned by the current user and a label through the API.
3. Create a budget through the UI for the current month and check that it shows 0%.
4. Create an operation with that label through the UI or API.
5. Reload the budget list and check that the usage text and percent changed.
Artifacts: `artifacts/budgets_ui_prototype.html`

## Validation
**Recommended: check every rule on both the server and the client, and back the uniqueness rule with a database constraint as well.**

| Rule | Server | Client (Angular reactive form) | Error |
|---|---|---|---|
| label is required | `@NotNull` on `label` | `Validators.required` on the select | 400 field error / `entity.validation.required` |
| month is required, format YYYY-MM with a valid month 01–12 | `@NotNull @Pattern("^\\d{4}-(0[1-9]\|1[0-2])$")` | `required` + the same `pattern`, using `<input type="month">`, which returns YYYY-MM natively | `entity.validation.required` / `budget.validation.month` "Use the format YYYY-MM" |
| limit is required and > 0 | `@NotNull @DecimalMin(value="0", inclusive=false)` | `required` + a custom `positive` validator (min 0.01) | `budget.validation.limitPositive` "Limit must be greater than 0" |
| one budget per user, label and month | the service pre-checks `existsBy…` (excluding its own id on update) and throws `BadRequestAlertException(..., "budget", "budgetexists")`. The DB unique constraint is the backstop if two requests race | the server error appears through `jhi-alert-error` with an i18n key `error.budgetexists` | 400 |
| ownership | non-owner, non-admin → **404** on GET, PUT, PATCH, DELETE and usage | — | 404 |
| client-sent `user` | ignored for non-admins, who are always forced to the current user | the user field is hidden from non-admins | — |
| id rules | standard JHipster: `idexists`, `idnull`, `idinvalid`, `idnotfound` | — | 400 |

**Edge cases**
- Usage with no matching operations returns spent 0, remaining = limit and 0%.
- Overspend: remaining is negative and percent is above 100. It is not capped in the API. The UI caps only the bar width at 100%.
- Month boundaries: an operation at `2026-11-30T23:59:59Z` counts toward 2026-11, and one at `2026-12-01T00:00:00Z` counts toward 2026-12. Both are UTC.
- Operations with no bank account, or whose account has no user, are never counted.
- Changing a budget's label or month through an edit triggers the uniqueness check again.
