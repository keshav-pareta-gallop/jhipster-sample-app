# UI/UX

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
