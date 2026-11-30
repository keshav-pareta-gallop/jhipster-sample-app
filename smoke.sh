#!/usr/bin/env bash
# Smoke checks for the "recurring operations, transfers, statements and CSV import" story.
# Runs against a freshly migrated database and creates every piece of data it needs.
# Usage: BASE_URL=http://127.0.0.1:8080 ./smoke.sh
set -euo pipefail
cd "$(dirname "$0")"

BASE_URL="${BASE_URL:-http://127.0.0.1:8080}"
BASE_URL="${BASE_URL%/}"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
FAILURES=0
STATUS=""

pass() { echo "PASS  $*"; }
fail() {
  echo "FAIL  $*"
  echo "      response ($STATUS): $(head -c 600 "$WORK/body" 2>/dev/null || true)"
  FAILURES=$((FAILURES + 1))
}

# json '<js expression on o>' < file : prints the value (objects as JSON, missing as empty)
json() {
  node -e '
    let d = "";
    process.stdin.on("data", c => (d += c)).on("end", () => {
      let v;
      try { v = new Function("o", "return (" + process.argv[1] + ")")(JSON.parse(d)); } catch (e) { v = undefined; }
      console.log(v === undefined || v === null ? "" : typeof v === "object" ? JSON.stringify(v) : String(v));
    });' "$1"
}

# call METHOD PATH TOKEN [JSON_BODY] : sets STATUS, body in $WORK/body, headers in $WORK/headers
call() {
  local method="$1" path="$2" token="$3" body="${4:-}"
  local args=(-sS -X "$method" -o "$WORK/body" -D "$WORK/headers" -w '%{http_code}' -H "Accept: application/json")
  [ -n "$token" ] && args+=(-H "Authorization: Bearer $token")
  [ -n "$body" ] && args+=(-H "Content-Type: application/json" --data "$body")
  STATUS="$(curl "${args[@]}" "$BASE_URL$path" || echo 000)"
}

field() { json "$1" < "$WORK/body"; }

expect_status() {
  local expected="$1" what="$2"
  if [ "$STATUS" = "$expected" ]; then pass "$what -> $STATUS"; else fail "$what: expected HTTP $expected"; fi
}

expect_equal() {
  local actual="$1" expected="$2" what="$3"
  if [ "$actual" = "$expected" ]; then pass "$what = $expected"; else fail "$what: expected '$expected' but was '$actual'"; fi
}

# same number? (1000 == 1000.00)
num_equal() { node -e 'process.exit(Math.abs(Number(process.argv[1]) - Number(process.argv[2])) < 0.005 ? 0 : 1)' "$1" "$2"; }

expect_amount() {
  local actual="$1" expected="$2" what="$3"
  if [ -n "$actual" ] && num_equal "$actual" "$expected"; then pass "$what = $expected"; else fail "$what: expected $expected but was '$actual'"; fi
}

authenticate() {
  local login="$1" attempt
  for attempt in $(seq 1 30); do
    call POST /api/authenticate "" "{\"username\":\"$login\",\"password\":\"$login\"}"
    if [ "$STATUS" = "200" ]; then
      field 'o.id_token'
      return 0
    fi
    sleep 2
  done
  # runs in a command substitution: report on stderr, the caller checks for an empty token
  echo "FAIL  authenticate as $login (HTTP $STATUS)" >&2
  echo ""
}

TODAY="$(node -e 'console.log(new Date().toISOString().slice(0, 10))')"
MONTH="${TODAY:0:7}"
PAST_START="$(node -e 'console.log(new Date(Date.now() - 3 * 864e5).toISOString().slice(0, 10))')"
SUFFIX="$(node -e 'console.log(Date.now().toString(36))')"
echo "Smoke checks against $BASE_URL (today $TODAY UTC)"

# --- authentication -----------------------------------------------------------------------------
USER_TOKEN="$(authenticate user)"
ADMIN_TOKEN="$(authenticate admin)"
if [ -z "$USER_TOKEN" ] || [ -z "$ADMIN_TOKEN" ]; then
  echo "SMOKE FAILED: cannot authenticate as user/user and admin/admin"
  exit 1
fi
pass "authenticated as user and admin"

# --- bank accounts with overdraft limits (AC3) ---------------------------------------------------
MAIN_NAME="Smoke Main $SUFFIX"
SAVINGS_NAME="Smoke Savings $SUFFIX"
call POST /api/bank-accounts "$USER_TOKEN" "{\"name\":\"$MAIN_NAME\",\"balance\":1000,\"overdraftLimit\":100}"
expect_status 201 "create account with overdraftLimit"
MAIN_ID="$(field 'o.id')"
call POST /api/bank-accounts "$USER_TOKEN" "{\"name\":\"$SAVINGS_NAME\",\"balance\":50}"
expect_status 201 "create account without overdraftLimit"
SAVINGS_ID="$(field 'o.id')"
expect_amount "$(field 'o.overdraftLimit')" 0 "omitted overdraftLimit defaults to"

call GET "/api/bank-accounts/$MAIN_ID" "$USER_TOKEN"
expect_status 200 "owner reads own account"
expect_equal "$(field 'o.user && o.user.login')" "user" "new account owner"

# --- transfers (AC4) -----------------------------------------------------------------------------
call POST /api/transfers "$USER_TOKEN" "{\"fromAccountId\":$MAIN_ID,\"toAccountId\":$SAVINGS_ID,\"amount\":100,\"description\":\"Monthly saving\"}"
expect_status 201 "transfer with description"
expect_amount "$(field 'o.fromBalance')" 900 "source balance after transfer"
expect_amount "$(field 'o.toBalance')" 150 "target balance after transfer"
REF="$(field 'o.transferRef')"
expect_equal "$(field 'o.debit.transferRef === o.credit.transferRef && o.debit.transferRef.length === 36')" "true" "debit and credit share transferRef $REF"

call POST /api/transfers "$USER_TOKEN" "{\"fromAccountId\":$SAVINGS_ID,\"toAccountId\":$MAIN_ID,\"amount\":10}"
expect_status 201 "transfer without description"
expect_equal "$(field 'o.debit.description')" "Transfer to $MAIN_NAME" "default debit description"
expect_equal "$(field 'o.credit.description')" "Transfer from $SAVINGS_NAME" "default credit description"

call POST /api/transfers "$USER_TOKEN" "{\"fromAccountId\":$SAVINGS_ID,\"toAccountId\":$MAIN_ID,\"amount\":1000}"
expect_status 400 "transfer above the overdraft limit"
expect_equal "$(field 'o.message')" "error.insufficientfunds" "insufficient funds error key"

call POST /api/transfers "$USER_TOKEN" "{\"fromAccountId\":$MAIN_ID,\"toAccountId\":$MAIN_ID,\"amount\":1}"
expect_status 400 "transfer to the same account"
expect_equal "$(field 'o.message')" "error.sameaccount" "same account error key"

call POST /api/transfers "$USER_TOKEN" "{\"fromAccountId\":$MAIN_ID,\"toAccountId\":$SAVINGS_ID,\"amount\":1.234}"
expect_status 400 "transfer amount with 3 decimals"

call GET "/api/bank-accounts/$SAVINGS_ID" "$USER_TOKEN"
expect_amount "$(field 'o.balance')" 140 "savings balance unchanged by rejected transfers"

# --- operations and the overdraft rule (AC3) ------------------------------------------------------
call POST /api/operations "$USER_TOKEN" "{\"date\":\"${TODAY}T09:00:00Z\",\"description\":\"Big purchase\",\"amount\":-2000,\"bankAccount\":{\"id\":$SAVINGS_ID}}"
expect_status 400 "debit below the overdraft limit"
expect_equal "$(field 'o.message')" "error.insufficientfunds" "operation insufficient funds key"

# --- recurring operation (AC1/AC2) ---------------------------------------------------------------
call POST /api/recurring-operations "$USER_TOKEN" "{\"amount\":-5,\"description\":\"Smoke gym\",\"frequency\":\"DAILY\",\"startDate\":\"$PAST_START\",\"active\":true,\"bankAccount\":{\"id\":$MAIN_ID}}"
expect_status 201 "create recurring operation without endDate, past startDate"
RECURRING_ID="$(field 'o.id')"
expect_equal "$(field 'o.nextRunDate')" "$PAST_START" "nextRunDate starts at startDate"
expect_equal "$(field 'o.endDate === undefined || o.endDate === null')" "true" "endDate omitted"

call POST /api/recurring-operations "$USER_TOKEN" "{\"amount\":-5,\"frequency\":\"WEEKLY\",\"startDate\":\"$TODAY\",\"endDate\":\"$PAST_START\",\"active\":true,\"bankAccount\":{\"id\":$MAIN_ID}}"
expect_status 400 "recurring operation ending before it starts"
expect_equal "$(field 'o.message')" "error.daterange" "date range error key"

call GET "/api/recurring-operations?sort=id,desc" "$USER_TOKEN"
expect_status 200 "list recurring operations"
expect_equal "$(field "o.some(r => r.id === $RECURRING_ID)")" "true" "own recurring operation listed"

# --- statement (AC6) -----------------------------------------------------------------------------
call GET "/api/bank-accounts/$MAIN_ID/statement?month=$MONTH" "$USER_TOKEN"
expect_status 200 "statement for $MONTH"
expect_equal "$(field 'typeof o.openingBalance === "number" && Array.isArray(o.labelTotals) && Array.isArray(o.operations)')" "true" "statement has openingBalance, operations and labelTotals"
expect_amount "$(field 'o.closingBalance')" 910 "closing balance"
expect_amount "$(field 'o.openingBalance')" 1000 "opening balance"
expect_equal "$(field 'o.labelTotals.some(t => t.label === "Unlabelled" && t.labelId == null)')" "true" "unlabelled operations grouped"

call GET "/api/bank-accounts/$MAIN_ID/statement?month=2026-13" "$USER_TOKEN"
expect_status 400 "statement with invalid month"
expect_equal "$(field 'o.message')" "error.invalidmonth" "invalid month error key"

# --- statement export (AC7) ----------------------------------------------------------------------
STATUS="$(curl -sS -o "$WORK/body" -D "$WORK/headers" -w '%{http_code}' -H "Authorization: Bearer $USER_TOKEN" -H "Accept: text/csv" "$BASE_URL/api/bank-accounts/$MAIN_ID/statement/export?month=$MONTH" || echo 000)"
expect_status 200 "statement export"
if grep -qi '^content-type: text/csv' "$WORK/headers"; then pass "export content type is text/csv"; else fail "export content type is not text/csv"; fi
if grep -qi "^content-disposition: attachment.*statement-$MAIN_ID-$MONTH.csv" "$WORK/headers"; then pass "export is an attachment statement-$MAIN_ID-$MONTH.csv"; else fail "export content disposition"; fi
if head -1 "$WORK/body" | grep -q '^date,description,amount,labels,balance'; then pass "export header row"; else fail "export header row"; fi

# --- CSV import preview + confirm (AC7) -------------------------------------------------------------
cat > "$WORK/import.csv" <<CSV
date,description,amount,labels
$TODAY,Smoke coffee,-3.50,
$TODAY,smoke coffee ,-3.5,
$TODAY,Bad amount,"1,5",
$TODAY,Transfer from $SAVINGS_NAME,10.00,
CSV
STATUS="$(curl -sS -o "$WORK/body" -w '%{http_code}' -H "Authorization: Bearer $USER_TOKEN" -F "file=@$WORK/import.csv;type=text/csv" "$BASE_URL/api/bank-accounts/$MAIN_ID/operations/import/preview" || echo 000)"
expect_status 200 "import preview"
expect_equal "$(field '[o.validCount, o.duplicateCount, o.errorCount].join("/")')" "1/2/1" "valid/duplicate/error counts"
expect_equal "$(field 'o.rows.map(r => r.status).join(",")')" "VALID,DUPLICATE,ERROR,DUPLICATE" "row statuses"
CONFIRM_BODY="$(json '({ includeDuplicates: false, rows: o.rows.filter(r => r.status !== "ERROR").map(r => ({ line: r.line, date: r.date, description: r.description, amount: r.amount, labels: r.labels })) })' < "$WORK/body")"

call GET "/api/bank-accounts/$MAIN_ID" "$USER_TOKEN"
expect_amount "$(field 'o.balance')" 910 "preview did not change the balance"

call POST "/api/bank-accounts/$MAIN_ID/operations/import/confirm" "$USER_TOKEN" "$CONFIRM_BODY"
expect_status 201 "import confirm"
expect_equal "$(field 'o.imported + "/" + o.skipped')" "1/2" "imported/skipped"
call GET "/api/bank-accounts/$MAIN_ID" "$USER_TOKEN"
expect_amount "$(field 'o.balance')" 906.50 "balance after import"

call POST "/api/bank-accounts/$MAIN_ID/operations/import/confirm" "$USER_TOKEN" "{\"rows\":[{\"line\":4,\"date\":\"$TODAY\",\"description\":\"Bad amount\",\"amount\":\"1,5\",\"labels\":\"\"}]}"
expect_status 400 "import confirm with a tampered invalid row"

# --- ownership (AC8) ------------------------------------------------------------------------------
call POST /api/bank-accounts "$ADMIN_TOKEN" "{\"name\":\"Smoke admin $SUFFIX\",\"balance\":10,\"overdraftLimit\":0,\"user\":{\"id\":1,\"login\":\"admin\"}}"
expect_status 201 "admin creates an account of their own"
ADMIN_ACCOUNT_ID="$(field 'o.id')"

call GET "/api/bank-accounts/$ADMIN_ACCOUNT_ID" "$USER_TOKEN"
expect_status 404 "user reads another user's account"
call GET "/api/bank-accounts/$ADMIN_ACCOUNT_ID/statement?month=$MONTH" "$USER_TOKEN"
expect_status 404 "user reads another user's statement"
call POST /api/transfers "$USER_TOKEN" "{\"fromAccountId\":$ADMIN_ACCOUNT_ID,\"toAccountId\":$MAIN_ID,\"amount\":1}"
expect_status 404 "user transfers from another user's account"
expect_equal "$(field 'o.message')" "error.accountnotfound" "foreign account error key"
call POST /api/recurring-operations "$USER_TOKEN" "{\"amount\":-1,\"frequency\":\"DAILY\",\"startDate\":\"$TODAY\",\"active\":true,\"bankAccount\":{\"id\":$ADMIN_ACCOUNT_ID}}"
expect_status 404 "user schedules on another user's account"
call GET "/api/bank-accounts" "$USER_TOKEN"
expect_equal "$(field "o.some(a => a.id === $ADMIN_ACCOUNT_ID)")" "false" "another user's account not listed"

call GET "/api/bank-accounts/$MAIN_ID/statement?month=$MONTH" "$ADMIN_TOKEN"
expect_status 200 "admin reads any statement"
call POST /api/transfers "$ADMIN_TOKEN" "{\"fromAccountId\":$ADMIN_ACCOUNT_ID,\"toAccountId\":$MAIN_ID,\"amount\":1}"
expect_status 404 "admin transfers between accounts of different owners"

echo
if [ "$FAILURES" -gt 0 ]; then
  echo "SMOKE FAILED: $FAILURES check(s) failed"
  exit 1
fi
echo "SMOKE PASSED"
