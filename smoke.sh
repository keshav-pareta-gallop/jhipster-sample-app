#!/usr/bin/env bash
# Smoke checks for the "Monthly budgets per label" story against a running backend.
# Usage: BASE_URL=http://localhost:8080 ./smoke.sh
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
BASE_URL="${BASE_URL%/}"
TMP="$(mktemp)"
trap 'rm -f "$TMP"' EXIT

STATUS=""
BODY=""
CHECKS=0

fail() {
  echo "FAIL: $*" >&2
  echo "  last status: $STATUS" >&2
  echo "  last body:   $BODY" >&2
  exit 1
}

pass() {
  CHECKS=$((CHECKS + 1))
  echo "ok   $*"
}

# req METHOD PATH TOKEN [JSON_BODY] [CONTENT_TYPE] -> sets STATUS and BODY
req() {
  local method="$1" path="$2" token="$3" data="${4:-}" ctype="${5:-application/json}"
  local args=(-sS -o "$TMP" -w '%{http_code}' -X "$method" -H "Accept: application/json")
  if [ -n "$token" ]; then
    args+=(-H "Authorization: Bearer $token")
  fi
  if [ -n "$data" ]; then
    args+=(-H "Content-Type: $ctype" --data "$data")
  fi
  STATUS="$(curl "${args[@]}" "$BASE_URL$path")" || fail "$method $path: curl error"
  BODY="$(cat "$TMP")"
}

# json EXPR -> evaluates EXPR against the parsed BODY (bound to d)
json() {
  J="$BODY" node -e 'const d = JSON.parse(process.env.J); const v = (new Function("d", "return (" + process.argv[1] + ");"))(d); process.stdout.write(String(typeof v === "object" ? JSON.stringify(v) : v) + "\n");' "$1"
}

expect_status() {
  local expected="$1" what="$2"
  [ "$STATUS" = "$expected" ] || fail "$what: expected HTTP $expected, got $STATUS"
  pass "$what -> HTTP $STATUS"
}

expect_json() {
  local expr="$1" expected="$2" what="$3"
  local actual
  actual="$(json "$expr")"
  [ "$actual" = "$expected" ] || fail "$what: expected $expr == $expected, got $actual"
  pass "$what ($expr == $expected)"
}

login() {
  req POST /api/authenticate "" "{\"username\":\"$1\",\"password\":\"$2\",\"rememberMe\":false}"
  [ "$STATUS" = "200" ] || fail "authenticate as $1: HTTP $STATUS"
  json 'd.id_token'
}

echo "Smoke checks for monthly budgets against $BASE_URL"

# --- 1. authenticate --------------------------------------------------------
USER_TOKEN="$(login user user)"
[ -n "$USER_TOKEN" ] || fail "no id_token for user"
pass "authenticated as user"
ADMIN_TOKEN="$(login admin admin)"
[ -n "$ADMIN_TOKEN" ] || fail "no id_token for admin"
pass "authenticated as admin"

# --- 2. fixtures: labels and a bank account owned by user -------------------
req GET /api/account "$USER_TOKEN"
expect_status 200 "GET /api/account as user"
USER_ID="$(json 'd.id')"

SUFFIX="$(date +%s)-$RANDOM"
req POST /api/labels "$USER_TOKEN" "{\"label\":\"smoke-$SUFFIX\"}"
expect_status 201 "create label smoke-$SUFFIX"
LABEL_ID="$(json 'd.id')"
req POST /api/labels "$USER_TOKEN" "{\"label\":\"smoke-other-$SUFFIX\"}"
expect_status 201 "create second label"
OTHER_LABEL_ID="$(json 'd.id')"

req POST /api/bank-accounts "$USER_TOKEN" "{\"name\":\"smoke-$SUFFIX\",\"balance\":1000,\"user\":{\"id\":$USER_ID,\"login\":\"user\"}}"
expect_status 201 "create bank account owned by user"
ACCOUNT_ID="$(json 'd.id')"

MONTH="$(date -u +%Y-%m)"
NOW="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
PREV_MONTH_DATE="$(node -e 'const n = new Date(); process.stdout.write(new Date(Date.UTC(n.getUTCFullYear(), n.getUTCMonth(), 0, 12)).toISOString())')"

# --- 3. create a budget without the optional user field ---------------------
req POST /api/budgets "$USER_TOKEN" "{\"month\":\"$MONTH\",\"limitAmount\":100,\"label\":{\"id\":$LABEL_ID}}"
expect_status 201 "POST /api/budgets for $MONTH, limit 100, no user field"
BUDGET_ID="$(json 'd.id')"
expect_json 'd.user.login' "user" "server assigned the owner"

# --- 4. usage with no operations --------------------------------------------
req GET "/api/budgets/$BUDGET_ID/usage" "$USER_TOKEN"
expect_status 200 "GET usage (no operations)"
expect_json 'Number(d.spent)' "0" "spent is 0"
expect_json 'Number(d.remaining)' "100" "remaining is 100"
expect_json 'Number(d.percentUsed)' "0" "percentUsed is 0"
expect_json 'd.label' "smoke-$SUFFIX" "usage carries the label text"

# --- 5. an operation with that label this month -----------------------------
req POST /api/operations "$USER_TOKEN" "{\"date\":\"$NOW\",\"amount\":85,\"bankAccount\":{\"id\":$ACCOUNT_ID},\"labels\":[{\"id\":$LABEL_ID}]}"
expect_status 201 "create operation of 85 with the label, dated now (no description)"
req GET "/api/budgets/$BUDGET_ID/usage" "$USER_TOKEN"
expect_status 200 "GET usage after the operation"
expect_json 'Number(d.spent)' "85" "spent is 85"
expect_json 'Number(d.remaining)' "15" "remaining is 15"
expect_json 'Number(d.percentUsed).toFixed(2)' "85.00" "percentUsed is 85.00"

# --- 6. operations that must not count --------------------------------------
req POST /api/operations "$USER_TOKEN" "{\"date\":\"$PREV_MONTH_DATE\",\"description\":\"previous month\",\"amount\":40,\"bankAccount\":{\"id\":$ACCOUNT_ID},\"labels\":[{\"id\":$LABEL_ID}]}"
expect_status 201 "create operation dated in the previous month"
req POST /api/operations "$USER_TOKEN" "{\"date\":\"$NOW\",\"description\":\"other label\",\"amount\":30,\"bankAccount\":{\"id\":$ACCOUNT_ID},\"labels\":[{\"id\":$OTHER_LABEL_ID}]}"
expect_status 201 "create operation with another label"
req GET "/api/budgets/$BUDGET_ID/usage" "$USER_TOKEN"
expect_status 200 "GET usage after non-matching operations"
expect_json 'Number(d.spent)' "85" "spent is still 85"

# --- 7/8. validation ---------------------------------------------------------
req POST /api/budgets "$USER_TOKEN" "{\"month\":\"$MONTH\",\"limitAmount\":50,\"label\":{\"id\":$LABEL_ID}}"
expect_status 400 "duplicate budget for the same label and month"
expect_json 'd.message' "error.budgetexists" "duplicate error key"
req POST /api/budgets "$USER_TOKEN" "{\"month\":\"$MONTH\",\"limitAmount\":0,\"label\":{\"id\":$OTHER_LABEL_ID}}"
expect_status 400 "limit 0 rejected"
req POST /api/budgets "$USER_TOKEN" "{\"month\":\"2026-13\",\"limitAmount\":10,\"label\":{\"id\":$OTHER_LABEL_ID}}"
expect_status 400 "month 2026-13 rejected"

# --- 9. ownership: admin's budget is invisible to user ----------------------
req POST /api/budgets "$ADMIN_TOKEN" "{\"month\":\"$MONTH\",\"limitAmount\":300,\"label\":{\"id\":$LABEL_ID}}"
expect_status 201 "admin creates its own budget"
expect_json 'd.user.login' "admin" "admin owns it"
ADMIN_BUDGET_ID="$(json 'd.id')"
req GET "/api/budgets/$ADMIN_BUDGET_ID" "$USER_TOKEN"
expect_status 404 "user GET admin's budget"
req PUT "/api/budgets/$ADMIN_BUDGET_ID" "$USER_TOKEN" "{\"id\":$ADMIN_BUDGET_ID,\"month\":\"$MONTH\",\"limitAmount\":1,\"label\":{\"id\":$LABEL_ID}}"
expect_status 404 "user PUT admin's budget"
req DELETE "/api/budgets/$ADMIN_BUDGET_ID" "$USER_TOKEN"
expect_status 404 "user DELETE admin's budget"
req GET "/api/budgets/$ADMIN_BUDGET_ID/usage" "$USER_TOKEN"
expect_status 404 "user GET usage of admin's budget"
req GET /api/budgets "$USER_TOKEN"
expect_status 200 "user lists budgets"
expect_json "d.some(b => b.id === $ADMIN_BUDGET_ID)" "false" "user's list excludes admin's budget"

# --- 10. admin sees all -----------------------------------------------------
req GET /api/budgets "$ADMIN_TOKEN"
expect_status 200 "admin lists budgets"
expect_json "d.some(b => b.id === $BUDGET_ID)" "true" "admin's list includes user's budget"

# --- 11. partial update -----------------------------------------------------
req PATCH "/api/budgets/$BUDGET_ID" "$USER_TOKEN" "{\"id\":$BUDGET_ID,\"limitAmount\":200}" "application/merge-patch+json"
expect_status 200 "PATCH limit only"
expect_json 'Number(d.limitAmount)' "200" "limit is now 200"
expect_json 'd.month' "$MONTH" "month unchanged"
req GET "/api/budgets/$BUDGET_ID/usage" "$USER_TOKEN"
expect_json 'Number(d.percentUsed).toFixed(2)' "42.50" "percentUsed is 42.50 after the new limit"

# --- 12. delete -------------------------------------------------------------
req DELETE "/api/budgets/$BUDGET_ID" "$USER_TOKEN"
expect_status 204 "user deletes own budget"
req GET "/api/budgets/$BUDGET_ID" "$USER_TOKEN"
expect_status 404 "deleted budget is gone"
req DELETE "/api/budgets/$ADMIN_BUDGET_ID" "$ADMIN_TOKEN"
expect_status 204 "admin deletes its budget"

echo "All $CHECKS smoke checks passed."
