#!/usr/bin/env bash
# Smoke checks for the banking story: recurring operations, transfers, statements, CSV export/import.
# Usage: BASE_URL=http://localhost:8080 ./smoke.sh   (exit code != 0 when any check fails)
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
BASE_URL="${BASE_URL%/}"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

FAILURES=0
pass() { echo "PASS  $1"; }
fail() {
  echo "FAIL  $1"
  FAILURES=$((FAILURES + 1))
}

# json <file> <js expression on d> : prints the value (empty when missing)
json() { node -e 'const fs=require("fs");let d;try{d=JSON.parse(fs.readFileSync(process.argv[1],"utf8"))}catch(e){process.exit(0)}const v=(new Function("d","return ("+process.argv[2]+")"))(d);if(v!==undefined&&v!==null)console.log(typeof v==="object"?JSON.stringify(v):v)' "$1" "$2"; }

# req <name> <method> <path> [curl args...] : body -> $TMP/<name>.json, headers -> $TMP/<name>.h, prints status
req() {
  local name="$1" method="$2" path="$3"
  shift 3
  curl -sS -o "$TMP/$name.json" -D "$TMP/$name.h" -w '%{http_code}' -X "$method" "$BASE_URL$path" "$@" || echo "000"
}

# check <description> <expected status> <actual status> [body file]
check() {
  if [ "$3" = "$2" ]; then
    pass "$1 -> $3"
  else
    fail "$1 -> expected $2, got $3"
    [ -n "${4:-}" ] && [ -f "$4" ] && head -c 600 "$4" && echo
  fi
}

echo "Smoke test against $BASE_URL"

# --- wait for the app -------------------------------------------------------------------------------------------
for i in $(seq 1 90); do
  if curl -fsS "$BASE_URL/management/health" > /dev/null 2>&1; then
    break
  fi
  if [ "$i" = 90 ]; then
    echo "FAIL  application not healthy at $BASE_URL/management/health"
    exit 1
  fi
  sleep 2
done
pass "GET /management/health is UP"

# --- authenticate -----------------------------------------------------------------------------------------------
code=$(req auth POST /api/authenticate -H 'Content-Type: application/json' -d '{"username":"admin","password":"admin","rememberMe":false}')
TOKEN=$(json "$TMP/auth.json" 'd.id_token')
if [ "$code" != 200 ] || [ -z "$TOKEN" ]; then
  echo "FAIL  POST /api/authenticate -> $code, no id_token"
  exit 1
fi
pass "POST /api/authenticate (admin) -> 200 with id_token"
AUTH=(-H "Authorization: Bearer $TOKEN")
JSON=(-H 'Content-Type: application/json')

TODAY=$(date +%Y-%m-%d)
MONTH=$(date +%Y-%m)
STAMP=$(date +%s)

# --- own data ---------------------------------------------------------------------------------------------------
code=$(req acc1 POST /api/bank-accounts "${AUTH[@]}" "${JSON[@]}" -d "{\"name\":\"smoke-from-$STAMP\",\"balance\":0,\"overdraftLimit\":0}")
check "POST /api/bank-accounts (source account)" 201 "$code" "$TMP/acc1.json"
A1=$(json "$TMP/acc1.json" 'd.id')
code=$(req acc2 POST /api/bank-accounts "${AUTH[@]}" "${JSON[@]}" -d "{\"name\":\"smoke-to-$STAMP\",\"balance\":0,\"overdraftLimit\":0}")
check "POST /api/bank-accounts (target account)" 201 "$code" "$TMP/acc2.json"
A2=$(json "$TMP/acc2.json" 'd.id')
if [ -z "$A1" ] || [ -z "$A2" ]; then
  echo "FAIL  could not create bank accounts, aborting"
  exit 1
fi

code=$(req credit POST /api/operations "${AUTH[@]}" "${JSON[@]}" \
  -d "{\"date\":\"${TODAY}T08:00:00Z\",\"description\":\"smoke salary\",\"amount\":500,\"bankAccount\":{\"id\":$A1}}")
check "POST /api/operations credit 500 on source account" 201 "$code" "$TMP/credit.json"

# --- recurring operations ---------------------------------------------------------------------------------------
code=$(req rlist GET '/api/recurring-operations?page=0&size=20' "${AUTH[@]}")
check "GET /api/recurring-operations" 200 "$code" "$TMP/rlist.json"

# endDate and labels omitted on purpose (optional fields).
code=$(req rcreate POST /api/recurring-operations "${AUTH[@]}" "${JSON[@]}" \
  -d "{\"amount\":-10,\"description\":\"smoke rent\",\"frequency\":\"MONTHLY\",\"startDate\":\"$TODAY\",\"active\":true,\"bankAccount\":{\"id\":$A1}}")
check "POST /api/recurring-operations MONTHLY without endDate" 201 "$code" "$TMP/rcreate.json"
NEXT=$(json "$TMP/rcreate.json" 'd.nextRunDate')
if [ "$code" = 201 ] && [ -n "$NEXT" ]; then pass "recurring operation has server-managed nextRunDate=$NEXT"; else fail "recurring operation nextRunDate missing"; fi

# --- transfers --------------------------------------------------------------------------------------------------
code=$(req transfer POST /api/transfers "${AUTH[@]}" "${JSON[@]}" -d "{\"fromAccountId\":$A1,\"toAccountId\":$A2,\"amount\":100,\"description\":\"smoke transfer\"}")
check "POST /api/transfers valid" 201 "$code" "$TMP/transfer.json"
REF=$(json "$TMP/transfer.json" 'd.transferRef')
if [ -n "$REF" ]; then pass "transfer returned transferRef=$REF"; else fail "transfer has no transferRef"; fi

# description omitted (optional field)
code=$(req same POST /api/transfers "${AUTH[@]}" "${JSON[@]}" -d "{\"fromAccountId\":$A1,\"toAccountId\":$A1,\"amount\":5}")
check "POST /api/transfers same account" 400 "$code" "$TMP/same.json"
MSG=$(json "$TMP/same.json" 'd.message')
if [ "$MSG" = "error.sameaccount" ]; then pass "same-account error key is error.sameaccount"; else fail "same-account error key was '$MSG'"; fi

code=$(req poor POST /api/transfers "${AUTH[@]}" "${JSON[@]}" -d "{\"fromAccountId\":$A2,\"toAccountId\":$A1,\"amount\":100000}")
check "POST /api/transfers insufficient funds" 422 "$code" "$TMP/poor.json"

# --- statement --------------------------------------------------------------------------------------------------
code=$(req stmt GET "/api/bank-accounts/$A1/statement?month=$MONTH" "${AUTH[@]}")
check "GET /api/bank-accounts/$A1/statement?month=$MONTH" 200 "$code" "$TMP/stmt.json"
OPENING=$(json "$TMP/stmt.json" 'd.openingBalance')
CLOSING=$(json "$TMP/stmt.json" 'd.closingBalance')
if [ -n "$OPENING" ] && [ -n "$CLOSING" ]; then pass "statement openingBalance=$OPENING closingBalance=$CLOSING"; else fail "statement has no opening/closing balance"; fi

code=$(req badmonth GET "/api/bank-accounts/$A1/statement?month=2024-13" "${AUTH[@]}")
check "GET statement with invalid month" 400 "$code" "$TMP/badmonth.json"

code=$(curl -sS -o "$TMP/stmt.csv" -D "$TMP/csv.h" -w '%{http_code}' "${AUTH[@]}" "$BASE_URL/api/bank-accounts/$A1/statement.csv?month=$MONTH" || echo 000)
check "GET /api/bank-accounts/$A1/statement.csv?month=$MONTH" 200 "$code" "$TMP/stmt.csv"
if grep -qi '^content-type: text/csv' "$TMP/csv.h"; then pass "statement.csv Content-Type is text/csv"; else fail "statement.csv Content-Type: $(grep -i '^content-type' "$TMP/csv.h" || true)"; fi
if grep -qi '^content-disposition: attachment' "$TMP/csv.h"; then pass "statement.csv is an attachment"; else fail "statement.csv has no attachment Content-Disposition"; fi
if [ "$(head -n 1 "$TMP/stmt.csv" | tr -d '\r')" = "date;description;amount;labels" ]; then pass "statement.csv header is date;description;amount;labels"; else fail "statement.csv header was '$(head -n 1 "$TMP/stmt.csv")'"; fi
if grep -q "smoke salary;500.00" "$TMP/stmt.csv"; then pass "statement.csv contains the salary row"; else fail "statement.csv misses the salary row"; cat "$TMP/stmt.csv"; fi

# --- CSV import -------------------------------------------------------------------------------------------------
printf 'date;description;amount;labels\n%s;smoke import coffee;-3.50;\n%s;smoke import bad;12.345;\n' "$TODAY" "$TODAY" > "$TMP/import.csv"
code=$(req preview POST "/api/bank-accounts/$A1/operations/import/preview" "${AUTH[@]}" -F "file=@$TMP/import.csv;type=text/csv")
check "POST import/preview (1 valid + 1 invalid row)" 200 "$code" "$TMP/preview.json"
INVALID=$(json "$TMP/preview.json" 'd.invalidCount')
VALID=$(json "$TMP/preview.json" 'd.validCount')
if [ "${INVALID:-0}" -ge 1 ] && [ "${VALID:-0}" -ge 1 ]; then pass "preview validCount=$VALID invalidCount=$INVALID"; else fail "preview counts valid=$VALID invalid=$INVALID"; fi

code=$(req stmt2 GET "/api/bank-accounts/$A1/statement?month=$MONTH" "${AUTH[@]}")
if [ "$(json "$TMP/stmt2.json" 'd.closingBalance')" = "$CLOSING" ]; then pass "preview saved nothing (closing balance unchanged)"; else fail "preview changed the balance"; fi

code=$(req confirmbad POST "/api/bank-accounts/$A1/operations/import/confirm" "${AUTH[@]}" "${JSON[@]}" \
  -d "{\"rows\":[{\"date\":\"$TODAY\",\"description\":\"smoke import zero\",\"amount\":0,\"labels\":[]}],\"includeDuplicates\":false}")
check "POST import/confirm with an invalid row" 400 "$code" "$TMP/confirmbad.json"

# includeDuplicates and labels omitted (optional fields)
code=$(req confirm POST "/api/bank-accounts/$A1/operations/import/confirm" "${AUTH[@]}" "${JSON[@]}" \
  -d "{\"rows\":[{\"date\":\"$TODAY\",\"description\":\"smoke import coffee\",\"amount\":-3.50}]}")
check "POST import/confirm (valid row)" 201 "$code" "$TMP/confirm.json"
IMPORTED=$(json "$TMP/confirm.json" 'd.imported')
if [ "$IMPORTED" = 1 ]; then pass "confirm imported=1 newBalance=$(json "$TMP/confirm.json" 'd.newBalance')"; else fail "confirm imported='$IMPORTED'"; fi

code=$(req preview2 POST "/api/bank-accounts/$A1/operations/import/preview" "${AUTH[@]}" -F "file=@$TMP/import.csv;type=text/csv")
DUP=$(json "$TMP/preview2.json" 'd.duplicateCount')
if [ "$code" = 200 ] && [ "${DUP:-0}" -ge 1 ]; then pass "re-preview flags the imported row as DUPLICATE"; else fail "re-preview duplicateCount='$DUP' (status $code)"; fi

# --- security ---------------------------------------------------------------------------------------------------
code=$(req anon GET /api/recurring-operations)
check "GET /api/recurring-operations unauthenticated" 401 "$code"
code=$(req anoncsv GET "/api/bank-accounts/$A1/statement.csv?month=$MONTH")
check "GET statement.csv unauthenticated" 401 "$code"

echo
if [ "$FAILURES" -gt 0 ]; then
  echo "SMOKE FAILED: $FAILURES check(s) failed"
  exit 1
fi
echo "SMOKE OK"
