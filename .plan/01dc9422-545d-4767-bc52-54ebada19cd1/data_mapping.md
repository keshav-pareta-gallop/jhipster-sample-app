# Data Mapping

**Recommended: add one new `budget` table that references the existing `label` and `jhi_user` tables. Existing tables don't change.**

Destination schema today (Liquibase): `jhi_user`, `jhi_authority`, `bank_account` (user_id FK), `label`, `operation` (bank_account_id FK), and `rel_operation__label`. Budget links to the existing `Label` entity by FK rather than storing free text. That keeps the usage query an exact id join on `rel_operation__label`, and renaming a label won't orphan its budgets.

```mermaid
erDiagram
    jhi_user ||--o{ budget : owns
    label ||--o{ budget : "budgeted by"
    jhi_user ||--o{ bank_account : owns
    bank_account ||--o{ operation : holds
    operation }o--o{ label : "rel_operation__label"
    budget {
        bigint id PK
        varchar month "YYYY-MM, length 7, not null"
        decimal limit_amount "precision 21,2, not null, gt 0"
        bigint label_id FK "not null"
        bigint user_id FK "not null"
    }
    label {
        bigint id PK
        varchar label
    }
    jhi_user {
        bigint id PK
        varchar login
    }
    bank_account {
        bigint id PK
        varchar name
        decimal balance
        bigint user_id FK
    }
    operation {
        bigint id PK
        timestamp date
        varchar description
        decimal amount
        bigint bank_account_id FK
    }
```

| Target column | Type | Rules | Source / notes |
|---|---|---|---|
| budget.id | bigint PK | from the shared `sequence_generator` | same as the other entities |
| budget.month | varchar(7) | not null, format `YYYY-MM` | the AC asks for a YYYY-MM string. It sorts correctly as text and is portable between H2 and Postgres |
| budget.limit_amount | decimal(21,2) | not null, > 0 | same precision as `operation.amount` and `bank_account.balance`. The column is named `limit_amount` because `limit` is a reserved SQL word |
| budget.label_id | bigint FK → label.id | not null | — |
| budget.user_id | bigint FK → jhi_user.id | not null | same pattern as `bank_account.user_id` |
| **unique** `ux_budget__user_label_month` | (user_id, label_id, month) | — | enforces one budget per user, label and month (AC1) |

**Liquibase**
- `changelog/<timestamp>_added_entity_Budget.xml`: createTable plus the unique constraint, with **no faker loadData**.
- `changelog/<timestamp>_added_entity_constraints_Budget.xml`: the two FKs. The label FK uses no cascade, so deleting a label that has budgets fails with a 4xx/5xx the same way it does for operations today.
- Both files are included in `master.xml` at the existing needles.

No legacy data needs migrating, because this is a new feature.
