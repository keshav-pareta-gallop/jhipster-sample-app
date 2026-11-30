# Validation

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
