# API Design

**Recommended: all endpoints sit under `/api` and are covered by the existing `/api/** authenticated()` rule. They follow the JHipster resource conventions: `HeaderUtil` alerts, `PaginationUtil` headers and problem-detail errors.**

| Method | Path | Body / params | Response |
|---|---|---|---|
| GET | `/api/recurring-operations` | pageable, `eagerload` | Paged list, owner-scoped (admins see all) |
| GET/POST/PUT/PATCH/DELETE | `/api/recurring-operations[/{id}]` | `RecurringOperation` entity, same as the existing generated resources | 200/201/204, 404 if not owned |
| POST | `/api/transfers` | `{fromAccountId, toAccountId, amount, description?}` | 201 `{transferRef, debit: Operation, credit: Operation, fromBalance, toBalance}` |
| GET | `/api/bank-accounts/{id}/statement?month=YYYY-MM` | — | `{account:{id,name}, month, openingBalance, closingBalance, totalCredits, totalDebits, operations:[…sorted by date], labelTotals:[{labelId,label,credits,debits,net,count}]}` |
| GET | `/api/bank-accounts/{id}/statement/export?month=YYYY-MM` | `Accept: text/csv` | CSV file: `date,description,amount,labels,balance` with a running balance column, then summary rows for opening and closing |
| POST | `/api/bank-accounts/{id}/operations/import/preview` | multipart `file` | `{rows:[{line, date, description, amount, labels, status: VALID/DUPLICATE/ERROR, errors:[{field,message}]}], validCount, duplicateCount, errorCount}`. Stateless: nothing is stored on the server. |
| POST | `/api/bank-accounts/{id}/operations/import/confirm` | `{rows:[{line,date,description,amount,labels}], includeDuplicates:false}` | 201 `{imported, skipped}`. The server re-runs the full validation and rejects the request if any submitted row is invalid. |

**Why stateless preview and confirm:** there is no preview-token store to expire or clean up, the work scales across instances, and running the validation twice is cheap at 5,000 rows.

**Existing endpoints that change:** `BankAccount` gains `overdraftLimit` in its JSON. Operation JSON gains read-only `recurringOperation {id}` and `transferRef`. Both are additive, so existing clients and tests keep working.

**Not adding:** `/api/transfers` GET. Transfers are queryable as operation pairs through `transferRef`, and a separate transfer history wasn't asked for.
