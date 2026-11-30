# Locked Decisions for Story b2acfd33-ecc9-4c23-9324-7e90492fd946

## Implementation Approach
**Recommended: stay inside the existing JHipster 9.4 monolith (Spring Boot + JPA + Liquibase + Angular standalone + Vitest + Cypress). Keep the generated entity, REST and Angular patterns. Put the new money logic in a thin `service/` layer so that every path that creates an operation goes through one balance rule.**

**Why:** Today the generated resources call repositories directly (`OperationResource` → `OperationRepository`). They never touch `BankAccount.balance` and never check ownership. Transfers, scheduled postings, CSV imports and the overdraft rule all need one transactional place that changes the balance. If each path did this itself, the logic would be copied four times.

**Backend (package `io.github.jhipster.sample`)**
- `domain/RecurringOperation` + `domain/enumeration/Frequency` (DAILY, WEEKLY, MONTHLY). Add `.jhipster/RecurringOperation.json` and an entry in `.yo-rc.json` `entities`.
- `service/AccountOwnershipService`: `requireAccessible(accountId)` returns the account if the current login owns it or the caller is `ROLE_ADMIN`. Otherwise it returns 404, so the endpoint doesn't reveal which accounts exist.
- `service/OperationPostingService.post(...)`: the **single write path**. It locks the account with `PESSIMISTIC_WRITE` `findByIdForUpdate`, enforces `balance + amount >= -overdraftLimit`, updates the balance and saves the Operation. The existing `OperationResource` create, update and delete also call it (update and delete reverse the old amount first). Operations with no account skip the balance logic, so legacy tests and data keep working.
- `service/TransferService.transfer(...)`: one `@Transactional` call. It locks both accounts in ascending-id order to avoid deadlocks, then posts −amount and +amount sharing one `transfer_ref` UUID. Any exception rolls back both.
- `service/RecurringOperationScheduler`: `@Scheduled(cron = "${application.recurring.cron:0 5 0 * * *}")`. `@EnableScheduling` already exists in `AsyncConfiguration`. It delegates to `RecurringOperationService.runDue(LocalDate)` with an injected `Clock`.
  - **Catch-up:** loops over every period with `nextRunDate <= today`. For each one it posts the operation, then advances `nextRunDate` in the same `REQUIRES_NEW` transaction for that recurring operation.
  - **Exactly-once:** the DB unique constraint on `(recurring_operation_id, period_date)` backs this up.
  - **End date:** once `nextRunDate > endDate`, the job sets `active=false`.
  - **MONTHLY:** dates are anchored to the start date's day-of-month (Jan 31 → Feb 28 → Mar 31).
  - **Overdraft failure:** the period is skipped and logged as WARN, then retried on the next run.
- `service/StatementService` + `StatementCsvExporter`; `service/OperationCsvImportService` (stateless `preview` and `confirm`).
- **REST:**
  - `RecurringOperationResource` (generated CRUD style, owner-scoped).
  - `TransferResource` (`POST /api/transfers`).
  - New `BankAccountResource` endpoints `GET /{id}/statement`, `GET /{id}/statement/export`, `POST /{id}/operations/import/preview`, `POST /{id}/operations/import/confirm`.
  - Response records go in `service/dto`.
- **CSV:** Apache Commons CSV (`org.apache.commons:commons-csv`).

**Frontend (`src/main/webapp/app/entities/`)**
- `recurring-operation/`: the full generated set (list, detail, update, delete, routes, service, form-service, model, test-samples).
- New `transfer/`, `statement/` and `operation-import/` folders, each with a standalone component, a service and `.spec.ts`.
- Routes go in `entity.routes.ts`, plus navbar entries and i18n JSON files in `i18n/en/`.

**Tests**
- Backend:
  - `RecurringOperationServiceTest` with a fixed `Clock`: exactly-once, catch-up, end date, month-end.
  - `TransferServiceIT`: atomicity, overdraft, same account, foreign account.
  - `StatementServiceTest`: the maths.
  - `OperationCsvImportServiceTest`.
  - `*ResourceIT` for the new endpoints.
- Frontend: Vitest specs for every new component and service.
- Cypress: `recurring-operation.cy.ts`, `transfer.cy.ts`, `statement.cy.ts`, `operation-import.cy.ts`, plus a fixture CSV.

## Data Mapping
**Recommended: add one new table and a few nullable columns. Existing tables stay in place.** Existing tables: `bank_account`, `operation`, `label`, `rel_operation__label`, `jhi_user`. New Liquibase changelogs follow the existing `YYYYMMDDHHmmss_added_entity_*` naming and are registered in `master.xml` after the existing includes.

```mermaid
erDiagram
    JHI_USER ||--o{ BANK_ACCOUNT : owns
    BANK_ACCOUNT ||--o{ OPERATION : has
    BANK_ACCOUNT ||--o{ RECURRING_OPERATION : schedules
    RECURRING_OPERATION ||--o{ OPERATION : generates
    RECURRING_OPERATION }o--o{ LABEL : tagged
    OPERATION }o--o{ LABEL : tagged
    BANK_ACCOUNT {
        bigint id PK
        varchar name
        decimal balance "21,2 existing"
        decimal overdraft_limit "21,2 NEW default 0"
        bigint user_id FK
    }
    OPERATION {
        bigint id PK
        timestamp date
        varchar description
        decimal amount "21,2"
        bigint bank_account_id FK
        bigint recurring_operation_id FK "NEW nullable"
        date period_date "NEW nullable"
        varchar transfer_ref "NEW nullable uuid"
        varchar import_hash "NEW nullable"
    }
    RECURRING_OPERATION {
        bigint id PK
        decimal amount "21,2"
        varchar description
        varchar frequency "DAILY WEEKLY MONTHLY"
        date start_date
        date end_date "nullable"
        date next_run_date
        boolean active
        bigint bank_account_id FK
    }
    REL_RECURRING_OPERATION__LABEL {
        bigint recurring_operation_id PK,FK
        bigint label_id PK,FK
    }
    LABEL {
        bigint id PK
        varchar label
    }
```

| Table / column | Change | Notes |
|---|---|---|
| `recurring_operation` | **NEW** | `amount decimal(21,2)` NOT NULL and signed (negative = debit, same as `operation.amount`). `frequency varchar(255)` holds the enum as a string. `active boolean` NOT NULL default true. `next_run_date` NOT NULL, initialised to `start_date` on create. FK `bank_account_id` NOT NULL. |
| `rel_recurring_operation__label` | **NEW** | Same join pattern as `rel_operation__label`. |
| `bank_account.overdraft_limit` | **ADD** `decimal(21,2)` NOT NULL `defaultValueNumeric=0` | Must be ≥ 0. Existing rows get 0. Add it to the entity, the Angular model and form, `bank_account.csv` fake data and the `.jhipster/BankAccount.json` field list. |
| `operation.recurring_operation_id` | **ADD** nullable FK → `recurring_operation(id)` `ON DELETE SET NULL` | Marks where a generated operation came from. Deleting a schedule keeps its history. |
| `operation.period_date` | **ADD** nullable `date` | The schedule period this operation was posted for. A **unique constraint `ux_operation_recurring_period (recurring_operation_id, period_date)`** guarantees exactly-once at the DB level. NULLs are allowed for manual operations on H2 and Postgres. |
| `operation.transfer_ref` | **ADD** nullable `varchar(36)` + index | The shared UUID that pairs a transfer's debit and credit. |
| `operation.import_hash` | **ADD** nullable `varchar(64)` + index | SHA-256 of `accountId|date(day)|amount|normalised description`, used for duplicate detection on import. Computed for every new operation inside `OperationPostingService`, so manual operations are covered too. A Liquibase `customChange`/SQL backfill is **not** needed: the duplicate check also falls back to a query on `(bank_account_id, date day, amount, lower(description))`. |

**Balance semantics:** `bank_account.balance` stays the stored **current** balance. From now on it is maintained by `OperationPostingService`, and existing data is not rebalanced.
- Statement **closing balance** = `balance − Σ amount of ops dated after the month`.
- **Opening balance** = `closing − Σ amount of ops in the month`.

This stays correct even though the existing fake data's balances don't equal the sum of its operations.

**Month boundaries:** `operation.date` is an `Instant`. Months are cut in **UTC** (`[YYYY-MM-01T00:00Z, next month)`), which matches how the generated Angular date pickers send dates. This is documented in the API.

No data migration is needed beyond `overdraft_limit` defaulting to 0. All changesets are additive and reversible (`rollback` drops the columns and table).

## UI/UX
**Recommended: use the existing JHipster Angular + Bootstrap 5 look. There is no DESIGN.md, `clientTheme: none`, and the styles come from `content/scss/_bootstrap-variables.scss` + `global.scss`. Reuse the generated building blocks: the `table table-striped table-entities` list layout, `h2#page-heading` with right-aligned `btn-info` Refresh and `btn-primary` Create buttons, `jhi-alert-error`/`jhi-alert`, `jhiSort`/`jhiSortBy`, `fa-icon`, `jhiTranslate` with i18n files in `i18n/en/`, and the reactive-form `*-form.service.ts` pattern. No new component library.**

**Navigation:** the navbar **Entities** dropdown gets *Recurring Operation*. A new **Banking** dropdown holds *Transfer*, *Statement* and *Import operations*. The bank-account detail and list rows get quick-link buttons (`btn-sm btn-secondary`) for *Statement* and *Import* that pre-select the account.

**Screens**
1. **Recurring Operations** (`/recurring-operation`): the standard generated list, detail, update and delete pages.
   - List columns: Account, Description, Amount (red if negative), Frequency badge, Start, End, Next run, Active, and actions.
   - The update form uses the generated select for account, a multi-select for labels, a select for frequency, and dates through `ngbDatepicker` like the existing forms. If the start date is in the past, an inline `alert-warning` says missed periods will be posted.
2. **Transfer** (`/transfer`): a single card form with From account, To account (the selected From account is disabled in this list), Amount and optional Description.
   - Shows the From account's *available* amount, which is balance + overdraft.
   - Submit shows `btn-primary` with a spinner.
   - Success shows an `alert-success` with both new balances and a "Make another" link.
   - Errors (`insufficientfunds`, `sameaccount`, `accountnotfound`) show translated messages in `jhi-alert-error`.
3. **Statement** (`/bank-account/:id/statement?month=YYYY-MM`, also reachable at `/statement`): an account select, a month input with ‹ › arrows, and an **Export CSV** button (`btn-outline-secondary`, which downloads via a blob).
   - Four summary cards: Opening, Credits, Debits, Closing.
   - A table of the month's operations with a running balance.
   - A **per-label breakdown** table (Label, Count, Credits, Debits, Net) with a thin Bootstrap `progress` bar showing each label's share of debits.
   - The month is kept in the URL query param so it can be bookmarked and tested with Cypress.
4. **Import operations** (`/operation-import`): a 3-step wizard (Upload → Preview → Done).
   - The preview table shows status badges: VALID green, DUPLICATE amber, ERROR red with the field messages.
   - Filter pills (All / Valid / Duplicates / Errors) and an "Include duplicates" switch.
   - **Confirm import (n rows)** is enabled only when at least one row will be imported. Rows with errors are never imported, and the button label says so.
   - "Download template" link.

Every interactive element gets a `data-cy` attribute for Cypress, following the existing `entityCreateButton` convention, e.g. `transferSubmit`, `statementMonth`, `importConfirm`. The attached prototype shows all four screens in the Bootstrap style.
Artifacts: `artifacts/banking_features_prototype__recurring__transfer__statement__import_.html`

## Validation
**Recommended: Bean Validation on the DTOs and entities handles input shape. Business rules are enforced in the services and reported as RFC 7807 problem details through the existing `ExceptionTranslator` and `BadRequestAlertException` (`entityName` + `errorKey`). The Angular `jhi-alert-error` already turns `error.<key>` into translated messages.**

**Recurring operation**
- `bankAccount`, `amount` (≠ 0), `frequency`, `startDate` and `active` are required. `description` is limited to 255 characters.
- If `endDate` is set it must be ≥ `startDate`, otherwise error `daterange`.
- The account must be accessible to the caller, otherwise 404.
- The client cannot set `nextRunDate`. It is set to `startDate` on create and recomputed if `startDate` or `frequency` changes before the first run.
- If `startDate` is in the past, the next scheduler run catches up on all past periods. The UI warns about this before save.

**Overdraft (AC3)**
- `overdraftLimit` is ≥ 0 and required, default 0.
- Any posting (manual, recurring, transfer or import) where `balance + amount < -overdraftLimit` fails with 400, `errorKey=insufficientfunds`. The message reads: "Operation would take balance of 'Main' to −120.00, below the overdraft limit of −100.00."
- Credits are never rejected.
- Editing an existing operation re-checks the rule using the balance after the change.

**Transfer (AC4)**
- `fromAccountId` and `toAccountId` are required.
- `amount` must be > 0 with at most 2 decimals.
- Errors:
  - `sameaccount` (400) when the two accounts are the same.
  - `accountnotfound` (404) when either account is missing or owned by someone else. This also applies to admins, who may only transfer between accounts of the **same owner**.
  - `insufficientfunds` (400) on overdraft.
- Everything runs in one transaction, so any failure leaves both balances and both operation sets unchanged. Tests assert this with balances read before and after.

**Statement (AC6)**
- `month` must match `^\d{4}-(0[1-9]|1[0-2])$`, otherwise 400 `invalidmonth`.
- Future months are allowed and return an empty result with opening = closing.
- Amounts use BigDecimal scale 2 with HALF_EVEN rounding.
- Per-label totals: an operation with several labels counts toward each label, and operations with no label are grouped under "Unlabelled". The UI says label totals may add up to more than the net change.

**CSV import (AC7)**
- Accepts `text/csv` up to 1 MB and 5,000 rows, UTF-8 with an optional BOM.
- Header `date,description,amount,labels`, delimiter `,` or `;` (auto-detected). This matches the statement export, so you can round-trip a file.
- Each row is validated:
  - `date` is ISO `yyyy-MM-dd` or `yyyy-MM-ddTHH:mm[:ss]Z`.
  - `amount` is a non-zero decimal with `.` as the separator and at most 2 decimals.
  - `description` is at most 255 characters.
  - `labels` are separated by `|` and must exist. Unknown labels are an error; labels are not created automatically.
- Row statuses:
  - **VALID**
  - **DUPLICATE**: the same account, day, amount and normalised description already exists in the DB or appears earlier in the file. It is shown and skipped by default, and can be included with a toggle.
  - **ERROR**: shown with a message per field.
- **Preview never writes to the DB.**
- **Confirm** re-validates on the server; it doesn't trust what the client sent back. It posts the VALID rows (plus any DUPLICATE rows the user chose to include) in date order through `OperationPostingService`, all in **one transaction**. If any row breaches the overdraft limit, nothing is saved and the response names the row.
- **Export:** `text/csv; charset=UTF-8`, `Content-Disposition: attachment; filename=statement-<account>-<YYYY-MM>.csv`. Cells that start with `= + - @` are prefixed with `'` to prevent CSV/formula injection. Negative amounts are numeric values, so they are not affected.

**Ownership (AC8):** every new endpoint resolves the account through `AccountOwnershipService`. Someone else's IDs return 404, not 403, so callers can't tell which IDs exist. Admins bypass the ownership check.

## API Design
**Recommended: all endpoints sit under `/api` and are covered by the existing `/api/** authenticated()` rule. They follow the JHipster resource conventions: `HeaderUtil` alerts, `PaginationUtil` headers and problem-detail errors.**

| Method | Path | Body / params | Response |
|---|---|---|---|
| GET | `/api/recurring-operations` | pageable, `eagerload` | Paged list, owner-scoped (admins see all) |
| GET/POST/PUT/PATCH/DELETE | `/api/recurring-operations[/{id}]` | `RecurringOperation` entity, same as the existing generated resources | 200/201/204, 404 if not owned |
| POST | `/api/transfers` | `{fromAccountId, toAccountId, amount, description?}` | 201 `{transferRef, debit: Operation, credit: Operation, fromBalance, toBalance}` |
| GET | `/api/bank-accounts/{id}/statement?month=YYYY-MM` | — | `{account:{id,name}, month, openingBalance, closingBalance, totalCredits, totalDebits, operations:[…sorted by date], labelTotals:[{labelId,label,credits,debits,net,count}]}` |
| GET | `/api/bank-accounts/{id}/statement/export?month=YYYY-MM` | `Accept: text/csv` | CSV file: `date,description,amount,labels,balance` with a running balance column, then summary rows for opening and closing |
| POST | `/api/bank-accounts/{id}/operations/import/preview` | multipart `file` | `{rows:[{line, date, description, amount, labels, status: VALID/DUPLICATE/ERROR, errors:[{field,message}]}], validCount, duplicateCount, errorCount}`. Stateless: nothing is stored on the server. |
| POST | `/api/bank-accounts/{id}/operations/import/confirm` | `{rows:[{line,date,description,amount,labels}], includeDuplicates:false}` | 201 `{imported, skipped}`. The server re-runs the full validation and rejects the request if any submitted row is invalid. |

**Why stateless preview and confirm:** there is no preview-token store to expire or clean up, the work scales across instances, and running the validation twice is cheap at 5,000 rows.

**Existing endpoints that change:** `BankAccount` gains `overdraftLimit` in its JSON. Operation JSON gains read-only `recurringOperation {id}` and `transferRef`. Both are additive, so existing clients and tests keep working.

**Not adding:** `/api/transfers` GET. Transfers are queryable as operation pairs through `transferRef`, and a separate transfer history wasn't asked for.
