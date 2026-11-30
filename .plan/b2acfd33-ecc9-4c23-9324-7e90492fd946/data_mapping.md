# Data Mapping

**Recommended: add one new table and a few nullable columns. Existing tables stay in place.** Existing tables: `bank_account`, `operation`, `label`, `rel_operation__label`, `jhi_user`. New Liquibase changelogs follow the existing `YYYYMMDDHHmmss_added_entity_*` naming and are registered in `master.xml` after the existing includes.

```mermaid
erDiagram
    JHI_USER ||--o{ BANK_ACCOUNT : owns
    BANK_ACCOUNT ||--o{ OPERATION : has
    BANK_ACCOUNT ||--o{ RECURRING_OPERATION : schedules
    RECURRING_OPERATION ||--o{ OPERATION : generates
    RECURRING_OPERATION }o--o{ LABEL : tagged
    OPERATION }o--o{ LABEL : tagged
    BANK_ACCOUNT {
        bigint id PK
        varchar name
        decimal balance "21,2 existing"
        decimal overdraft_limit "21,2 NEW default 0"
        bigint user_id FK
    }
    OPERATION {
        bigint id PK
        timestamp date
        varchar description
        decimal amount "21,2"
        bigint bank_account_id FK
        bigint recurring_operation_id FK "NEW nullable"
        date period_date "NEW nullable"
        varchar transfer_ref "NEW nullable uuid"
        varchar import_hash "NEW nullable"
    }
    RECURRING_OPERATION {
        bigint id PK
        decimal amount "21,2"
        varchar description
        varchar frequency "DAILY WEEKLY MONTHLY"
        date start_date
        date end_date "nullable"
        date next_run_date
        boolean active
        bigint bank_account_id FK
    }
    REL_RECURRING_OPERATION__LABEL {
        bigint recurring_operation_id PK,FK
        bigint label_id PK,FK
    }
    LABEL {
        bigint id PK
        varchar label
    }
```

| Table / column | Change | Notes |
|---|---|---|
| `recurring_operation` | **NEW** | `amount decimal(21,2)` NOT NULL and signed (negative = debit, same as `operation.amount`). `frequency varchar(255)` holds the enum as a string. `active boolean` NOT NULL default true. `next_run_date` NOT NULL, initialised to `start_date` on create. FK `bank_account_id` NOT NULL. |
| `rel_recurring_operation__label` | **NEW** | Same join pattern as `rel_operation__label`. |
| `bank_account.overdraft_limit` | **ADD** `decimal(21,2)` NOT NULL `defaultValueNumeric=0` | Must be ≥ 0. Existing rows get 0. Add it to the entity, the Angular model and form, `bank_account.csv` fake data and the `.jhipster/BankAccount.json` field list. |
| `operation.recurring_operation_id` | **ADD** nullable FK → `recurring_operation(id)` `ON DELETE SET NULL` | Marks where a generated operation came from. Deleting a schedule keeps its history. |
| `operation.period_date` | **ADD** nullable `date` | The schedule period this operation was posted for. A **unique constraint `ux_operation_recurring_period (recurring_operation_id, period_date)`** guarantees exactly-once at the DB level. NULLs are allowed for manual operations on H2 and Postgres. |
| `operation.transfer_ref` | **ADD** nullable `varchar(36)` + index | The shared UUID that pairs a transfer's debit and credit. |
| `operation.import_hash` | **ADD** nullable `varchar(64)` + index | SHA-256 of `accountId|date(day)|amount|normalised description`, used for duplicate detection on import. Computed for every new operation inside `OperationPostingService`, so manual operations are covered too. A Liquibase `customChange`/SQL backfill is **not** needed: the duplicate check also falls back to a query on `(bank_account_id, date day, amount, lower(description))`. |

**Balance semantics:** `bank_account.balance` stays the stored **current** balance. From now on it is maintained by `OperationPostingService`, and existing data is not rebalanced.
- Statement **closing balance** = `balance − Σ amount of ops dated after the month`.
- **Opening balance** = `closing − Σ amount of ops in the month`.

This stays correct even though the existing fake data's balances don't equal the sum of its operations.

**Month boundaries:** `operation.date` is an `Instant`. Months are cut in **UTC** (`[YYYY-MM-01T00:00Z, next month)`), which matches how the generated Angular date pickers send dates. This is documented in the API.

No data migration is needed beyond `overdraft_limit` defaulting to 0. All changesets are additive and reversible (`rollback` drops the columns and table).
