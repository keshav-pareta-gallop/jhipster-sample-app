# Validation

**Recommended: check every rule in three places: Angular form, Bean Validation on the entity, and the database. The uniqueness rule also gets an explicit service check so the error message is clear.**

| Rule | Angular (form + message) | Server | DB |
|---|---|---|---|
| Label required | `Validators.required` → `entity.validation.required` | `@NotNull label` | `label_id NOT NULL` + FK |
| Month required, format `YYYY-MM` | `<input type="month">` + `Validators.pattern(/^\d{4}-(0[1-9]\|1[0-2])$/)` → `budget.validation.monthFormat` | `@NotNull @Pattern(regexp="^\\d{4}-(0[1-9]\|1[0-2])$")` | `varchar(7) NOT NULL` |
| Limit required, > 0 | `Validators.required`, `Validators.min(0.01)` → `entity.validation.required` / `budget.validation.limitPositive` ("Limit must be greater than 0") | `@NotNull @DecimalMin(value="0", inclusive=false) @Digits(integer=19, fraction=2)` | `decimal(21,2) NOT NULL` |
| One budget per user + label + month | Server error shown through `jhi-alert-error` ("A budget for this label and month already exists") | `BudgetService` checks `existsByUserIdAndLabelIdAndMonth[AndIdNot]` → `BadRequestAlertException(…, "budget", "budgetexists")` → 400 | `ux_budget__user_label_month` unique constraint as the safety net. Also map `DataIntegrityViolationException` to the same 400 for concurrent requests |
| Owner set by the server | No user field on the form | Any `user` in the body is ignored; current user is used on create, original owner kept on update | `user_id NOT NULL` |

**Edge cases and errors**
- POST with an id → 400 `idexists`.
- PUT/PATCH with missing or mismatched id → 400 `idnull` / `idinvalid` (same as the existing resources).
- Budget not found **or not owned by the user** → 404 on GET, PUT, PATCH, DELETE and `/usage`.
- Changing the label or month on edit runs the uniqueness check again (excluding the budget itself).
- A label that doesn't exist → 400 (FK / validation).
- Usage with no matching operations → `spent=0, remaining=limit, percentUsed=0`.
- Spending over the limit → `remaining` is negative and `percentUsed` is over 100 (not capped, not an error).
- Months in the past or future are allowed (planning ahead or reviewing history).
- Deleting a Label that has budgets fails on the FK. Leave this as it is (same as Operation today). Cascading deletes are out of scope.
