# Validation

**Recommended: check every rule on both the server and the client, and back the uniqueness rule with a database constraint as well.**

| Rule | Server | Client (Angular reactive form) | Error |
|---|---|---|---|
| label is required | `@NotNull` on `label` | `Validators.required` on the select | 400 field error / `entity.validation.required` |
| month is required, format YYYY-MM with a valid month 01–12 | `@NotNull @Pattern("^\\d{4}-(0[1-9]\|1[0-2])$")` | `required` + the same `pattern`, using `<input type="month">`, which returns YYYY-MM natively | `entity.validation.required` / `budget.validation.month` "Use the format YYYY-MM" |
| limit is required and > 0 | `@NotNull @DecimalMin(value="0", inclusive=false)` | `required` + a custom `positive` validator (min 0.01) | `budget.validation.limitPositive` "Limit must be greater than 0" |
| one budget per user, label and month | the service pre-checks `existsBy…` (excluding its own id on update) and throws `BadRequestAlertException(..., "budget", "budgetexists")`. The DB unique constraint is the backstop if two requests race | the server error appears through `jhi-alert-error` with an i18n key `error.budgetexists` | 400 |
| ownership | non-owner, non-admin → **404** on GET, PUT, PATCH, DELETE and usage | — | 404 |
| client-sent `user` | ignored for non-admins, who are always forced to the current user | the user field is hidden from non-admins | — |
| id rules | standard JHipster: `idexists`, `idnull`, `idinvalid`, `idnotfound` | — | 400 |

**Edge cases**
- Usage with no matching operations returns spent 0, remaining = limit and 0%.
- Overspend: remaining is negative and percent is above 100. It is not capped in the API. The UI caps only the bar width at 100%.
- Month boundaries: an operation at `2026-11-30T23:59:59Z` counts toward 2026-11, and one at `2026-12-01T00:00:00Z` counts toward 2026-12. Both are UTC.
- Operations with no bank account, or whose account has no user, are never counted.
- Changing a budget's label or month through an edit triggers the uniqueness check again.
