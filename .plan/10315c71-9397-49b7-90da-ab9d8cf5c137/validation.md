# Validation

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
