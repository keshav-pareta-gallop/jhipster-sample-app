# Locked Decisions for Story 10315c71-9397-49b7-90da-ab9d8cf5c137

## Implementation Approach
**Recommended: add a thin service layer for money-moving logic; keep JHipster entity/Resource/Angular patterns for CRUD.**

Today `BankAccountResource` / `OperationResource` call repositories directly, there is no service layer for entities, `BankAccount.balance` is a plain CRUD field nothing maintains, and no endpoint filters by owner. This story needs balance integrity, ownership and a scheduler, so business rules move into services; Resources stay thin.

**Backend (package `io.github.jhipster.sample`)**
- `domain/RecurringOperation` + `domain/enumeration/Frequency` (DAILY/WEEKLY/MONTHLY). JHipster-style entity (fluent setters, `@Cache`, `@JsonIgnoreProperties`), plus `.jhipster/RecurringOperation.json` so the generator stays in sync.
- `service/OperationPostingService`: the only place that posts money. Locks the account (`@Lock(PESSIMISTIC_WRITE)` `findByIdForUpdate`), checks `balance + amount ≥ −overdraftLimit`, adjusts `balance`, saves the Operation. `OperationResource` create/update/delete go through it (update/delete apply the delta), so balance stays consistent from now on. Operations with no bank account (allowed by the existing schema/tests) skip the balance step.
- `service/OwnershipService` (wraps `SecurityUtils`): `assertCanAccess(BankAccount)`; `ROLE_ADMIN` bypasses. Retrofitted into `BankAccountResource`, `OperationResource` and all new endpoints (non-admin list = `findByUserIsCurrentUser`; non-admin create sets `user` = current user). Non-owned ids return **404**.
- `service/RecurringOperationService` + `web/rest/RecurringOperationResource` (`/api/recurring-operations`, CRUD + PATCH, paginated like Operation).
- `service/RecurringOperationScheduler`: `@Scheduled(cron = "${application.recurring.cron:0 5 0 * * *}")` (scheduling is already enabled in `AsyncConfiguration` and disabled in `testdev/testprod`, so tests call the service directly with an injected `Clock`). Each due recurring op runs in its own `REQUIRES_NEW` transaction: while `nextRunDate ≤ today` and `nextRunDate ≤ endDate` (if set) → post one Operation stamped with `recurring_operation_id` + `occurrence_date`, advance `nextRunDate` by frequency (MONTHLY anchored on the `startDate` day, clamped to month end). The loop is the catch-up; reaching the end date sets `active=false`. **Exactly-once** comes from a DB unique constraint on `(recurring_operation_id, occurrence_date)` plus `@Version` on the recurring op — a duplicate insert is caught and skipped, so a second node or a re-run cannot double-post. If a scheduled debit would break the overdraft limit, that occurrence is not posted, `nextRunDate` stays put and it is retried next run (WARN logged) — money is never silently dropped.
- Catch-up also runs once on `ApplicationReadyEvent`, so a restart catches up straight away.
- `service/TransferService` + `web/rest/TransferResource` (`POST /api/transfers`): one `@Transactional`; locks both accounts **in ascending id order** (deadlock-safe), validates ownership/same-account/funds, posts a debit and a credit sharing a `transfer_ref` UUID. Any exception rolls back both.
- `service/StatementService` + endpoints on `BankAccountResource`: `GET /{id}/statement?month=YYYY-MM` and `GET /{id}/statement.csv?month=`. Opening = `balance − Σ(amount where date ≥ monthStart)`; closing = opening + Σ(month). Works even though the faker seed balances don't reconcile with seed operations.
- `service/OperationCsvService` + `POST /api/bank-accounts/{id}/operations/import/preview` (multipart, no writes) and `/import/confirm` (re-validates server-side, saves all-or-nothing). CSV via **`jackson-dataformat-csv`** (same Jackson family already on the classpath).
- Month boundaries use the app time zone through a `Clock` bean, so tests can pin time.

**Frontend (Angular standalone components, signals, ng-bootstrap — same as `entities/bank-account`)**
- `entities/recurring-operation/` generated-style list/detail/update/delete + routes + i18n.
- `banking/transfer/`, `banking/statement/`, `banking/csv-import/` feature folders with their own services and `*.spec.ts`; routes registered in `entity.routes.ts`, menu items in `navbar.html`.

**Tests** — new `*IT` per resource/service (scheduler exactly-once, catch-up, end date; transfer atomicity/limits/ownership; statement maths; CSV validation), unit tests for frequency date maths; Vitest specs for every new component/service; Cypress `recurring-operation.cy.ts`, `transfer.cy.ts`, `statement.cy.ts`, `csv-import.cy.ts`. Existing `BankAccountResourceIT` / `OperationResourceIT` create unowned accounts as `@WithMockUser`; they will be updated to assign the mock user as owner so they keep passing under the new ownership rules.

## Data Mapping
**Recommended: one new table (+ join table), additive columns on existing `bank_account` and `operation`. No data is moved; existing tables are extended, not recreated.**

Existing destination schema (Liquibase, `master.xml`): `jhi_user`, `bank_account(id, name, balance decimal(21,2), user_id)`, `label(id, label)`, `operation(id, date, description, amount decimal(21,2), bank_account_id)`, `rel_operation__label`. New changelogs follow the same naming: `YYYYMMDDHHmmss_added_entity_RecurringOperation.xml`, `..._added_entity_constraints_RecurringOperation.xml`, and an incremental `..._update_banking_columns.xml` placed under the `jhipster-needle-liquibase-add-incremental-changelog` needle. Uses the existing `sequence_generator` and `${datetimeType}` properties.

```mermaid
erDiagram
    jhi_user ||--o{ bank_account : owns
    bank_account ||--o{ operation : has
    bank_account ||--o{ recurring_operation : schedules
    recurring_operation ||--o{ operation : generates
    recurring_operation }o--o{ label : "rel_recurring_operation__label"
    operation }o--o{ label : "rel_operation__label"
    bank_account {
        bigint id PK
        varchar name
        decimal balance "21,2 existing"
        decimal overdraft_limit "NEW 21,2 not null default 0"
        bigint user_id FK
    }
    operation {
        bigint id PK
        datetime date
        varchar description
        decimal amount "21,2 signed"
        bigint bank_account_id FK
        bigint recurring_operation_id FK "NEW nullable"
        date occurrence_date "NEW nullable"
        varchar transfer_ref "NEW nullable uuid pairs debit and credit"
    }
    recurring_operation {
        bigint id PK
        bigint bank_account_id FK "not null"
        decimal amount "21,2 signed not zero"
        varchar description "255 not null"
        varchar frequency "DAILY WEEKLY MONTHLY"
        date start_date "not null"
        date end_date "nullable"
        date next_run_date "not null"
        boolean active "default true"
        int version "optimistic lock"
    }
    rel_recurring_operation__label {
        bigint recurring_operation_id PK,FK
        bigint label_id PK,FK
    }
    label {
        bigint id PK
        varchar label
    }
```

| Table | Column | Change | Notes / transformation |
|---|---|---|---|
| `bank_account` | `overdraft_limit` | ADD `decimal(21,2) NOT NULL DEFAULT 0` | Existing rows get 0 (AC3). Must be ≥ 0. |
| `operation` | `recurring_operation_id` | ADD `bigint NULL`, FK → `recurring_operation.id` `ON DELETE SET NULL` | Marks generated operations (AC2); history survives deleting the schedule. |
| `operation` | `occurrence_date` | ADD `date NULL` | The period the posting belongs to. |
| `operation` | — | ADD UNIQUE `ux_operation_recurring_occurrence (recurring_operation_id, occurrence_date)` | DB-level exactly-once guarantee. NULLs (manual ops) don't collide on H2/Postgres. |
| `operation` | `transfer_ref` | ADD `varchar(36) NULL` + index | Pairs debit/credit of one transfer. |
| `operation` | — | ADD index `(bank_account_id, date)` | Statement & duplicate-detection queries. |
| — | `recurring_operation` | NEW table | Columns per diagram; FK `bank_account_id` NOT NULL; index `(active, next_run_date)` for the scheduler scan. |
| — | `rel_recurring_operation__label` | NEW join table | Same shape as `rel_operation__label`; labels copied onto each generated operation. |
| — | `frequency` | `varchar(255)` enum string | JHipster `@Enumerated(EnumType.STRING)` convention. |

- Fake data: add `fake-data/recurring_operation.csv` (faker context only) so dev has examples; no change to `data/*.csv`.
- No transfer table: a transfer is two `operation` rows sharing `transfer_ref`, matching AC4 ("paired debit and credit") and keeping statements/CSV export automatically correct.
- No change to `balance` values in existing rows; from this story on, `OperationPostingService` keeps it in sync.

## UI/UX
**Recommended: stay inside the existing JHipster Bootstrap 5 + ng-bootstrap look (dark `navbar bg-dark`, `table table-striped` entity lists, `btn-info/primary/danger` action groups, `jhi-alert`/`jhi-alert-error`, Font Awesome icons, i18n via `jhiTranslate`). No new design system — there is no DESIGN.md; `_bootstrap-variables.scss` only sets small radii and white body.**

**Navigation** — new navbar dropdown **"Banking"** (shown when logged in, next to "Entities") with: Recurring Operations, Transfer, Statement, Import CSV. Recurring Operation is also added to the Entities menu (generator convention). Bank account detail page gets "Statement" and "Import CSV" buttons pre-selecting that account.

**Screens**
1. **Recurring Operations list** (`/recurring-operation`) — clone of `bank-account.html`: sortable columns Account, Description, Amount (red/green), Frequency badge, Start, End, Next run, Active toggle badge, View/Edit/Delete; account filter select; pagination via the existing `jhi-item-count` + `ngb-pagination`.
2. **Recurring Operation create/edit** — same form layout as `bank-account-update.html`: account select (own accounts only), amount, description, labels multi-select, frequency select, start date / end date (`ngbDatepicker` per `datepicker-adapter.ts`), active checkbox. Read-only "Next run" on edit. Inline warning when start date is in the past: "3 past occurrences will be posted on the next run."
3. **Transfer** (`/transfer`) — single card: From / To account selects showing balance + available (balance + overdraft), the To list excludes the chosen From; amount; description. Submit → success `alert-success` with both new balances and the transfer reference, or `alert-danger` with the server message (insufficient funds / same account). Form resets on success.
4. **Statement** (`/statement?account=&month=`) — account select + month picker (`<input type="month">`) + prev/next month buttons; four summary cards (Opening, Credits, Debits, Closing); **per-label breakdown** table with a proportional bar per label; operations table (date, description, labels badges, amount, "recurring"/"transfer" source badge); "Export CSV" button. Query params kept in URL so it is bookmarkable.
5. **CSV import** (`/import`) — 3-step wizard: (1) choose account + file (format hint + sample download), (2) **preview** table with row status badges VALID / DUPLICATE / INVALID, per-row error text, counters, "include duplicates" toggle, projected balance; Confirm disabled while any INVALID row exists, (3) result alert with count imported and link to the statement.

**Stable `data-cy` hooks** for Cypress: `recurringOperationHeading`, `entityCreateButton`, `transferFrom`, `transferTo`, `transferAmount`, `transferSubmit`, `transferResult`, `statementMonth`, `statementOpening`, `statementClosing`, `labelBreakdown`, `exportCsv`, `importFile`, `importPreviewTable`, `importConfirm`.

Accessibility: labelled form controls, `aria-describedby` on errors, amounts carry sign text not just colour. See prototype for all five screens (clickable nav, working preview/confirm flow).
Artifacts: `artifacts/banking_features_prototype.html`

## Validation
**Recommended: Bean Validation on entities/DTOs for shape, service-layer checks for business rules, DB constraints as the last line of defence; Angular reactive-form validators mirror the server.**

**Recurring operation (AC1/AC2)**
- Required: bankAccount (owned by caller), amount ≠ 0 (signed: negative = debit), description 1–255, frequency, startDate.
- `endDate` ≥ `startDate` if set. `nextRunDate` is server-managed: set to `startDate` on create (startDate may be in the past → catch-up posts the past periods on the next run; UI warns "N past occurrences will be posted").
- Editing amount/labels/description affects future postings only; editing `startDate`/`frequency` recomputes `nextRunDate` to the first period ≥ today not already posted. Deactivating (`active=false`) stops posting; reactivating does **not** back-fill skipped periods (nextRunDate jumps to the next future period).
- MONTHLY on day 29–31 clamps to the month's last day; anchored on startDate's day so Jan 31 → Feb 28 → Mar 31.

**Scheduler edge cases (AC2)**
- Exactly once per period: unique `(recurring_operation_id, occurrence_date)`; duplicate-key on insert ⇒ treat as already posted and advance.
- Catch-up: posts every missed period in date order, each with its own `occurrence_date` and operation `date` = occurrence date at 00:00 app zone.
- End date inclusive; after the last occurrence `active=false`.
- Overdraft would be breached ⇒ that occurrence is **not** posted, `nextRunDate` is not advanced, WARN logged; retried on the next run (no silent skipping). One failing schedule never blocks others (per-item transaction).

**Overdraft (AC3)**
- `overdraftLimit` ≥ 0, default 0, 2 decimals. Rule applies to every debit through `OperationPostingService` (manual operation, edit, transfer, recurring, CSV import): reject if `balance + amount < −overdraftLimit`. Credits are always allowed. Error `error.insufficientfunds`: "Insufficient funds: this operation would take the balance to −120.00, below the overdraft limit of 100.00."
- Lowering an overdraft limit below the current negative balance is rejected.

**Transfers (AC4)**
- amount > 0, ≤ 2 decimals; from ≠ to (`error.sameaccount`); both accounts owned by the caller — admins may transfer only between accounts belonging to the same user (`error.differentowners`); funds checked against overdraft. Both accounts locked in id order; any failure rolls back both legs.

**Statement (AC6)**
- `month` must parse as `YYYY-MM`; future months allowed (empty, opening = closing = current-projected balance). Month bounds `[first day 00:00, next month first day 00:00)` in app zone. Amounts BigDecimal, HALF_EVEN, scale 2. An operation with multiple labels counts toward each label in the breakdown (UI notes that label totals can exceed the net); the "Unlabelled" bucket captures the rest. Invariant tested: closing − opening = Σ month amounts.

**CSV import (AC7)**
- File: UTF-8 (BOM tolerated), ≤ 1 MB, ≤ 1 000 rows, header required `date;description;amount;labels` (case-insensitive, `,` or `;`).
- Per row: date ISO `yyyy-MM-dd` and not in the future; amount numeric, non-zero, ≤ 2 decimals; description ≤ 255; labels must exist (unknown label = error, no implicit creation). Every row gets a status and all its errors (not fail-fast).
- Duplicate = same account + same date + same amount + same description (trimmed, case-insensitive) as an existing operation **or** an earlier row in the same file. Flagged `DUPLICATE`, excluded by default; user may tick to include.
- Confirm re-validates server-side; any invalid row or overdraft breach ⇒ nothing saved. Balance check is on the cumulative result in date order.

**Ownership (AC8)** — 404 for non-owned resources; 401 unauthenticated; admins bypass ownership on reads/writes.

**Frontend** — reactive-form validators (`required`, `min`, pattern for 2 decimals), date-range cross-field validator, disabled submit until valid, server problem messages rendered through `jhi-alert-error`; inline field errors use the existing `form-text text-danger` pattern from `bank-account-update.html`.

## API Design
**Recommended: REST under `/api`, JHipster conventions (entity JSON bodies for CRUD, `HeaderUtil` alerts, `X-Total-Count`/`Link` pagination, RFC 7807 problem responses via the existing `ExceptionTranslator`). Dedicated DTO records only for the non-CRUD endpoints.**

| Method & path | Purpose | Body / params | Success | Errors |
|---|---|---|---|---|
| `GET/POST/PUT/PATCH/DELETE /api/recurring-operations[/{id}]` | CRUD (AC1) | `RecurringOperation` JSON; `?page&size&sort`; optional `?bankAccountId=` | 200/201/204 | 400 validation, 404 not owned/not found |
| `POST /api/transfers` | Transfer (AC4) | `TransferRequestDTO {fromAccountId, toAccountId, amount, description?}` | **201** `TransferResultDTO {transferRef, debitOperation, creditOperation, fromBalance, toBalance}` | 400 `error.sameaccount`, 400 `error.invalidamount`, **422** `error.insufficientfunds` (with `available`), 404 account not owned |
| `GET /api/bank-accounts/{id}/statement?month=YYYY-MM` | Statement (AC6) | `month` required, ISO `YearMonth` | 200 `StatementDTO {accountId, accountName, month, openingBalance, closingBalance, totalCredits, totalDebits, operations[], labelTotals[{labelId, label, credits, debits, net}]}` (unlabelled ops grouped as "Unlabelled") | 400 bad month, 404 |
| `GET /api/bank-accounts/{id}/statement.csv?month=` | CSV export (AC7) | — | 200 `text/csv; charset=UTF-8`, `Content-Disposition: attachment; filename="statement-{account}-{YYYY-MM}.csv"` | 400, 404 |
| `POST /api/bank-accounts/{id}/operations/import/preview` | CSV preview (AC7) | `multipart/form-data` `file` (≤ 1 MB, ≤ 1 000 rows) | 200 `ImportPreviewDTO {rows[{line, date, description, amount, labels[], status: VALID/INVALID/DUPLICATE, errors[]}], validCount, invalidCount, duplicateCount, resultingBalance}` — **no writes** | 400 unreadable file/headers, 413 too large |
| `POST /api/bank-accounts/{id}/operations/import/confirm` | Save (AC7) | JSON `{rows:[{date, description, amount, labels[]}], includeDuplicates:false}` (client sends back the previewed rows) | 201 `{imported, skippedDuplicates, newBalance}` | 400 if any row now invalid (server re-validates, all-or-nothing), 422 overdraft |

- **Ownership** on every endpoint: non-admin requests against another user's account/recurring op → 404. Admin list endpoints return all; non-admin lists are filtered (also applied to existing `/api/bank-accounts` and `/api/operations`).
- `BankAccount` JSON gains `overdraftLimit`; `Operation` JSON gains read-only `recurringOperation {id, description}`, `occurrenceDate`, `transferRef`.
- CSV format (same columns both ways so an export can be re-imported): `date;description;amount;labels` — `;` separator (matches the Liquibase CSVs), ISO `yyyy-MM-dd`, `.` decimal, labels `|`-separated by name. Import also accepts `,` (auto-detected from header). The statement CSV contains operation rows only so it round-trips; opening/closing balances live in the JSON and on the page.
- New error keys added to `ErrorConstants` and i18n `error.json`, so `jhi-alert-error` shows translated messages.
- Angular services: `RecurringOperationService` (generated pattern), `TransferService`, `StatementService` (`getStatement`, `downloadCsv` via `responseType: 'blob'`), `OperationImportService`, all using `ApplicationConfigService.getEndpointFor(...)` relative URLs.
