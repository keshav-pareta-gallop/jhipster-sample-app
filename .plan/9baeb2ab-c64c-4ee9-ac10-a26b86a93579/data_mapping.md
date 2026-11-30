# Data Mapping

**Recommended: one new `budget` table that links to the existing `jhi_user` and `label` tables. No existing table changes.**

The project already has `jhi_user`, `label`, `bank_account`, `operation` and `rel_operation__label` (from the 2015 JHipster changelogs). `label` is shared by everyone: it has no owner. That makes Budget the place that ties a user to a label for a month.

```mermaid
erDiagram
    JHI_USER ||--o{ BUDGET : owns
    LABEL ||--o{ BUDGET : "budgeted by"
    JHI_USER ||--o{ BANK_ACCOUNT : owns
    BANK_ACCOUNT ||--o{ OPERATION : has
    OPERATION }o--o{ LABEL : "rel_operation__label"
    BUDGET {
        bigint id PK
        varchar month "YYYY-MM, length 7, not null"
        decimal limit_amount "precision 21,2, not null, gt 0"
        bigint label_id FK "not null"
        bigint user_id FK "not null"
    }
    JHI_USER {
        bigint id PK
        varchar login UK
    }
    LABEL {
        bigint id PK
        varchar label
    }
    BANK_ACCOUNT {
        bigint id PK
        bigint user_id FK
    }
    OPERATION {
        bigint id PK
        timestamp date
        decimal amount
        bigint bank_account_id FK
    }
```

| Target column | Type | Source / rule |
|---|---|---|
| `budget.id` | bigint PK | Shared `sequenceGenerator`, like the other entities |
| `budget.month` | varchar(7) | New. Stored as `YYYY-MM` text (sorts correctly, easy to compare, no timezone problems) |
| `budget.limit_amount` | decimal(21,2) | New. Same precision as `operation.amount` and `bank_account.balance`. Named `limit_amount` because `limit` is a reserved word in SQL |
| `budget.label_id` | bigint FK → `label.id` | Existing table, not null |
| `budget.user_id` | bigint FK → `jhi_user.id` | Existing table, not null. Set by the server from the logged-in user |
| constraint `ux_budget__user_label_month` | unique (`user_id`,`label_id`,`month`) | Enforces "one budget per user, label and month" in the database |

**Liquibase** (follows the existing two-file pattern):
- `20261130000000_added_entity_Budget.xml`: creates the table and adds the unique constraint. Optional `faker`-context CSV `fake-data/budget.csv` with 3–4 rows for the default `admin`/`user` accounts.
- `20261130000000_added_entity_constraints_Budget.xml`: foreign keys `fk_budget__label_id` and `fk_budget__user_id`.
- Both are included in `master.xml` at the jhipster needles. Also add `.jhipster/Budget.json` and the `entities` entry in `.yo-rc.json` so the JHipster metadata stays consistent.

**Usage is calculated, not stored.** There is no `spent` column. It is computed on each request from `operation` ⋈ `bank_account` ⋈ `rel_operation__label`. No legacy data needs migrating: this is a new feature.
