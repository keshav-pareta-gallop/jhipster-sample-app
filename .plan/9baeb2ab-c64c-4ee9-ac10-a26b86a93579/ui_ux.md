# UI/UX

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
