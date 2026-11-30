# API Design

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
