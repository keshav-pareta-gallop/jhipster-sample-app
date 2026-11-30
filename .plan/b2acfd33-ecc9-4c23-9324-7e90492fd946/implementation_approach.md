# Implementation Approach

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
