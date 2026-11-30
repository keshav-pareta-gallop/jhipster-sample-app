# UI/UX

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
