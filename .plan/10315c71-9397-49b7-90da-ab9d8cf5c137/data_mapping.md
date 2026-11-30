# Data Mapping

**Recommended: one new table (+ join table), additive columns on existing `bank_account` and `operation`. No data is moved; existing tables are extended, not recreated.**

Existing destination schema (Liquibase, `master.xml`): `jhi_user`, `bank_account(id, name, balance decimal(21,2), user_id)`, `label(id, label)`, `operation(id, date, description, amount decimal(21,2), bank_account_id)`, `rel_operation__label`. New changelogs follow the same naming: `YYYYMMDDHHmmss_added_entity_RecurringOperation.xml`, `..._added_entity_constraints_RecurringOperation.xml`, and an incremental `..._update_banking_columns.xml` placed under the `jhipster-needle-liquibase-add-incremental-changelog` needle. Uses the existing `sequence_generator` and `${datetimeType}` properties.

```mermaid
erDiagram
    jhi_user ||--o{ bank_account : owns
    bank_account ||--o{ operation : has
    bank_account ||--o{ recurring_operation : schedules
    recurring_operation ||--o{ operation : generates
    recurring_operation }o--o{ label : "rel_recurring_operation__label"
    operation }o--o{ label : "rel_operation__label"
    bank_account {
        bigint id PK
        varchar name
        decimal balance "21,2 existing"
        decimal overdraft_limit "NEW 21,2 not null default 0"
        bigint user_id FK
    }
    operation {
        bigint id PK
        datetime date
        varchar description
        decimal amount "21,2 signed"
        bigint bank_account_id FK
        bigint recurring_operation_id FK "NEW nullable"
        date occurrence_date "NEW nullable"
        varchar transfer_ref "NEW nullable uuid pairs debit and credit"
    }
    recurring_operation {
        bigint id PK
        bigint bank_account_id FK "not null"
        decimal amount "21,2 signed not zero"
        varchar description "255 not null"
        varchar frequency "DAILY WEEKLY MONTHLY"
        date start_date "not null"
        date end_date "nullable"
        date next_run_date "not null"
        boolean active "default true"
        int version "optimistic lock"
    }
    rel_recurring_operation__label {
        bigint recurring_operation_id PK,FK
        bigint label_id PK,FK
    }
    label {
        bigint id PK
        varchar label
    }
```

| Table | Column | Change | Notes / transformation |
|---|---|---|---|
| `bank_account` | `overdraft_limit` | ADD `decimal(21,2) NOT NULL DEFAULT 0` | Existing rows get 0 (AC3). Must be ≥ 0. |
| `operation` | `recurring_operation_id` | ADD `bigint NULL`, FK → `recurring_operation.id` `ON DELETE SET NULL` | Marks generated operations (AC2); history survives deleting the schedule. |
| `operation` | `occurrence_date` | ADD `date NULL` | The period the posting belongs to. |
| `operation` | — | ADD UNIQUE `ux_operation_recurring_occurrence (recurring_operation_id, occurrence_date)` | DB-level exactly-once guarantee. NULLs (manual ops) don't collide on H2/Postgres. |
| `operation` | `transfer_ref` | ADD `varchar(36) NULL` + index | Pairs debit/credit of one transfer. |
| `operation` | — | ADD index `(bank_account_id, date)` | Statement & duplicate-detection queries. |
| — | `recurring_operation` | NEW table | Columns per diagram; FK `bank_account_id` NOT NULL; index `(active, next_run_date)` for the scheduler scan. |
| — | `rel_recurring_operation__label` | NEW join table | Same shape as `rel_operation__label`; labels copied onto each generated operation. |
| — | `frequency` | `varchar(255)` enum string | JHipster `@Enumerated(EnumType.STRING)` convention. |

- Fake data: add `fake-data/recurring_operation.csv` (faker context only) so dev has examples; no change to `data/*.csv`.
- No transfer table: a transfer is two `operation` rows sharing `transfer_ref`, matching AC4 ("paired debit and credit") and keeping statements/CSV export automatically correct.
- No change to `balance` values in existing rows; from this story on, `OperationPostingService` keeps it in sync.
