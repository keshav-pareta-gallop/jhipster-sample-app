# UI/UX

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
