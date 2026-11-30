# Implementation Approach

**Recommended: build `Budget` the same way JHipster builds entities, and put the ownership and usage logic in a thin `BudgetService`.**

**Backend (`io.github.jhipster.sample`)**
- `domain/Budget.java`: follows the `BankAccount` pattern (SEQUENCE `sequenceGenerator`, `@Cache READ_WRITE`, fluent setters, id-based equals). Fields: `month` (String `YYYY-MM`), `limitAmount` (BigDecimal 21,2), `@ManyToOne Label label` (required), `@ManyToOne User user` (required).
- `repository/BudgetRepository.java`:
  - `findByUserIsCurrentUser()` uses the same SpEL `?#{authentication.name}` query already in `BankAccountRepository`.
  - eager `left join fetch label, user` queries.
  - `existsByUserIdAndLabelIdAndMonth(..)` and a variant that excludes the current id.
  - a JPQL `sumSpent(userId, labelId, from, to)`: `select coalesce(sum(o.amount),0) from Operation o join o.labels l where l.id=:labelId and o.bankAccount.user.id=:userId and o.date >= :from and o.date < :to`.
- `service/BudgetService.java` (`@Transactional`): handles create, update, partial update, find, delete and usage.
  - **Ownership:** non-admins can only reach rows where `budget.user.login == current login`. If they don't own the budget, they get **404**, which avoids revealing that it exists. `ROLE_ADMIN` sees and can change every budget (`SecurityUtils.hasCurrentUserThisAuthority(ADMIN)`).
  - **Owner assignment:** on create and update the server always sets `user`. Non-admins get the current user and any `user` value in the request is ignored. An admin who leaves `user` empty becomes the owner.
  - **Usage:** month boundaries come from `YearMonth.parse(month)`, from the 1st at 00:00 **UTC** up to the 1st of the next month. The app already stores Instants in UTC (`HibernateTimeZoneIT`).
- `service/dto/BudgetUsageDTO` (record): `budgetId, label, month, limit, spent, remaining, percentUsed`. `remaining = limit − spent` and can be negative. `percentUsed = spent/limit×100` at scale 2 HALF_UP. There is no divide-by-zero risk because limit > 0.
- `web/rest/BudgetResource.java` at `/api/budgets`: POST, PUT/{id}, PATCH/{id}, GET (list), GET/{id}, DELETE/{id}, **GET/{id}/usage**. It uses the existing `HeaderUtil`/`ResponseUtil`/`BadRequestAlertException` conventions and delegates to `BudgetService`. `/api/**` is already authenticated by `SecurityConfiguration`, so no security config change is needed.
- **Spent definition:** the plain SUM of `operation.amount` for operations that carry the label, sit in a bank account owned by the budget's user, and are dated in that month. Operations without a bank account or owner are excluded. All seeded amounts are positive and `Operation` has no debit/credit flag, so we sum the raw amounts as the acceptance criteria say.

**Frontend (`src/main/webapp/app/entities/budget/`)**: a mirror of the `label`/`bank-account` modules:
- `budget.model.ts`, `budget.routes.ts`, `service/budget.service.ts` (plus `getUsage(id)`), `list/`, `detail/`, `update/` (with `budget-form.service.ts`), `delete/`, `budget.test-samples.ts`.
- Register the route in `entities/entity.routes.ts`.
- Add the menu entry at the `jhipster-needle-add-entity-to-menu` marker.
- Add `i18n/en/budget.json` and the `global.json` menu key.
- Register the entity in `.yo-rc.json` `entities` and `.jhipster/Budget.json`.

**Tests**
- `BudgetTest`/`BudgetTestSamples`/`BudgetAsserts`.
- `BudgetServiceTest` (unit, Mockito): usage math covering 0%, 80%, >100% and the month boundaries.
- `BudgetResourceIT`:
  - CRUD
  - duplicate → 400
  - user A can't GET, PUT or DELETE user B's budget → 404
  - admin sees all
  - usage sums only matching label, user and month
- Angular `.spec.ts` for the list, update, form service, service and delete dialog.
- Cypress `e2e/entity/budget.cy.ts`.
- Existing tests stay untouched apart from the navbar and menu additions.

**Out of scope:** Gatling simulation, faker CSV seed data for budgets (this keeps the existing e2e and IT data predictable), and a DTO/MapStruct layer (existing entities expose the domain objects directly).
