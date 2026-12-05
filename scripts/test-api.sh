#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
PASS_COUNT=0

log_pass() {
  PASS_COUNT=$((PASS_COUNT + 1))
  printf '[PASS %02d] %s\n' "$PASS_COUNT" "$1"
}

fail() {
  printf '[FAIL] %s\n' "$1" >&2
  exit 1
}

wait_for_server() {
  for _ in $(seq 1 40); do
    local code
    code=$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/api/v1/test-rbac/public" || true)
    if [ "$code" = "200" ]; then
      return 0
    fi
    sleep 1
  done
  fail "Server did not become ready at $BASE_URL within 40s"
}

http_call() {
  local method="$1"
  local path="$2"
  local token="${3:-}"
  local body="${4:-}"

  local tmp_file
  tmp_file=$(mktemp)
  local -a args=(-s -S -o "$tmp_file" -w '%{http_code}' -X "$method")
  if [ -n "$token" ]; then
    args+=(-H "Authorization: Bearer $token")
  fi
  if [ -n "$body" ]; then
    args+=(-H "Content-Type: application/json" -d "$body")
  fi

  local status
  status=$(curl "${args[@]}" "$BASE_URL$path")
  local resp
  resp=$(cat "$tmp_file")
  rm -f "$tmp_file"
  printf '%s\n%s' "$status" "$resp"
}

assert_status_and_code() {
  local label="$1"
  local expected_status="$2"
  local expected_code="$3"
  local method="$4"
  local path="$5"
  local token="${6:-}"
  local body="${7:-}"

  local raw status resp
  raw=$(http_call "$method" "$path" "$token" "$body")
  status=$(printf '%s\n' "$raw" | head -n1)
  resp=$(printf '%s\n' "$raw" | tail -n +2)

  if [ "$status" != "$expected_status" ]; then
    fail "$label: expected HTTP $expected_status, got $status | body=$resp"
  fi

  if [ -n "$expected_code" ]; then
    python3 -c '
import json, sys
data = json.loads(sys.argv[1])
actual = data.get("code")
expected = sys.argv[2]
if actual != expected:
    raise SystemExit(f"expected code={expected}, got {actual} | body={sys.argv[1]}")
' "$resp" "$expected_code" || fail "$label: unexpected JSON code"
  fi

  log_pass "$label (HTTP $status)"
}

login_and_extract() {
  local username="$1"
  local password="$2"
  local expected_role="$3"

  local raw status resp
  raw=$(http_call POST "/api/v1/auth/login" "" "{\"identifier\":\"$username\",\"password\":\"$password\"}")
  status=$(printf '%s\n' "$raw" | head -n1)
  resp=$(printf '%s\n' "$raw" | tail -n +2)

  if [ "$status" != "200" ]; then
    fail "Login $username/$password expected 200, got $status | body=$resp"
  fi

  python3 -c '
import json, sys
payload = json.loads(sys.argv[1])
data = payload.get("data") or {}
user = data.get("user") or {}
actual_role = user.get("role")
if actual_role != sys.argv[2]:
    raise SystemExit(f"expected role={sys.argv[2]}, got {actual_role}")
if not data.get("accessToken") or not data.get("refreshToken"):
    raise SystemExit("missing tokens")
print(data["accessToken"])
print(data["refreshToken"])
' "$resp" "$expected_role"
}

echo "=== 0. Waiting for server at $BASE_URL ==="
wait_for_server
log_pass "Server is ready at $BASE_URL"

echo "=== 1. Checking Swagger / OpenAPI ==="
API_DOCS_RAW=$(http_call GET "/v3/api-docs")
API_DOCS_STATUS=$(printf '%s\n' "$API_DOCS_RAW" | head -n1)
API_DOCS_BODY=$(printf '%s\n' "$API_DOCS_RAW" | tail -n +2)
[ "$API_DOCS_STATUS" = "200" ] || fail "GET /v3/api-docs expected 200, got $API_DOCS_STATUS | body=$API_DOCS_BODY"

python3 -c '
import json, sys
doc = json.loads(sys.argv[1])
if "openapi" not in doc:
    raise SystemExit("missing openapi version field")
paths = doc.get("paths") or {}
for required in ["/api/v1/auth/login", "/api/v1/auth/me", "/api/v1/users", "/api/v1/users/{id}/unlock", "/api/v1/test-rbac/admin-only"]:
    if required not in paths:
        raise SystemExit(f"missing path {required} in OpenAPI spec")
schemes = ((doc.get("components") or {}).get("securitySchemes") or {})
if "bearerAuth" not in schemes:
    raise SystemExit("missing bearerAuth securityScheme")
me_params = (paths["/api/v1/auth/me"].get("get") or {}).get("parameters") or []
for p in me_params:
    if p.get("name") == "principal":
        raise SystemExit("/api/v1/auth/me leaked @AuthenticationPrincipal parameter in Swagger")
' "$API_DOCS_BODY"
log_pass "OpenAPI /v3/api-docs valid, bearerAuth present, no leaked principal param"

SWAGGER_TMP=$(mktemp)
SWAGGER_STATUS=$(curl -s -L -o "$SWAGGER_TMP" -w '%{http_code}' "$BASE_URL/swagger-ui.html")
SWAGGER_HTML=$(cat "$SWAGGER_TMP")
rm -f "$SWAGGER_TMP"
[ "$SWAGGER_STATUS" = "200" ] || fail "Swagger UI expected HTTP 200 after redirect, got $SWAGGER_STATUS"
python3 -c '
import sys
if "Swagger UI" not in sys.argv[1]:
    raise SystemExit("Swagger UI marker missing in HTML")
' "$SWAGGER_HTML"
log_pass "Swagger UI /swagger-ui.html renders (HTTP 200)"

echo "=== 2. Checking Login (admin/admin, teacher/teacher, student/student) ==="
mapfile -t ADMIN_TOKENS < <(login_and_extract admin admin ADMIN)
ADMIN_ACCESS="${ADMIN_TOKENS[0]}"
ADMIN_REFRESH="${ADMIN_TOKENS[1]}"
log_pass "Login admin/admin (ADMIN)"

mapfile -t TEACHER_TOKENS < <(login_and_extract teacher teacher TEACHER)
TEACHER_ACCESS="${TEACHER_TOKENS[0]}"
TEACHER_REFRESH="${TEACHER_TOKENS[1]}"
log_pass "Login teacher/teacher (TEACHER)"

mapfile -t STUDENT_TOKENS < <(login_and_extract student student STUDENT)
STUDENT_ACCESS="${STUDENT_TOKENS[0]}"
STUDENT_REFRESH="${STUDENT_TOKENS[1]}"
log_pass "Login student/student (STUDENT)"

assert_status_and_code "Wrong password rejected" 401 AUTH_INVALID_CREDENTIALS POST "/api/v1/auth/login" "" '{"identifier":"admin","password":"wrongpassword"}'

echo "=== 3. Checking Unauthenticated & Invalid JWT ==="
assert_status_and_code "Public endpoint without token" 200 SUCCESS GET "/api/v1/test-rbac/public"
assert_status_and_code "Authenticated endpoint without token" 401 UNAUTHORIZED GET "/api/v1/test-rbac/authenticated"
assert_status_and_code "Authenticated endpoint with fake JWT" 401 AUTH_INVALID_TOKEN GET "/api/v1/test-rbac/authenticated" "fake.invalid.token"

echo "=== 4. Checking RBAC Matrix ==="
assert_status_and_code "authenticated as ADMIN" 200 SUCCESS GET "/api/v1/test-rbac/authenticated" "$ADMIN_ACCESS"
assert_status_and_code "authenticated as TEACHER" 200 SUCCESS GET "/api/v1/test-rbac/authenticated" "$TEACHER_ACCESS"
assert_status_and_code "authenticated as STUDENT" 200 SUCCESS GET "/api/v1/test-rbac/authenticated" "$STUDENT_ACCESS"

assert_status_and_code "admin-only as ADMIN" 200 SUCCESS GET "/api/v1/test-rbac/admin-only" "$ADMIN_ACCESS"
assert_status_and_code "admin-only as TEACHER" 403 FORBIDDEN GET "/api/v1/test-rbac/admin-only" "$TEACHER_ACCESS"
assert_status_and_code "admin-only as STUDENT" 403 FORBIDDEN GET "/api/v1/test-rbac/admin-only" "$STUDENT_ACCESS"

assert_status_and_code "teacher-only as TEACHER" 200 SUCCESS GET "/api/v1/test-rbac/teacher-only" "$TEACHER_ACCESS"
assert_status_and_code "teacher-only as ADMIN" 403 FORBIDDEN GET "/api/v1/test-rbac/teacher-only" "$ADMIN_ACCESS"
assert_status_and_code "teacher-only as STUDENT" 403 FORBIDDEN GET "/api/v1/test-rbac/teacher-only" "$STUDENT_ACCESS"

assert_status_and_code "student-only as STUDENT" 200 SUCCESS GET "/api/v1/test-rbac/student-only" "$STUDENT_ACCESS"
assert_status_and_code "student-only as ADMIN" 403 FORBIDDEN GET "/api/v1/test-rbac/student-only" "$ADMIN_ACCESS"
assert_status_and_code "student-only as TEACHER" 403 FORBIDDEN GET "/api/v1/test-rbac/student-only" "$TEACHER_ACCESS"

assert_status_and_code "teacher-or-admin as ADMIN" 200 SUCCESS GET "/api/v1/test-rbac/teacher-or-admin" "$ADMIN_ACCESS"
assert_status_and_code "teacher-or-admin as TEACHER" 200 SUCCESS GET "/api/v1/test-rbac/teacher-or-admin" "$TEACHER_ACCESS"
assert_status_and_code "teacher-or-admin as STUDENT" 403 FORBIDDEN GET "/api/v1/test-rbac/teacher-or-admin" "$STUDENT_ACCESS"

assert_status_and_code "EXAM_CREATE as ADMIN" 200 SUCCESS GET "/api/v1/test-rbac/permission/exam-create" "$ADMIN_ACCESS"
assert_status_and_code "EXAM_CREATE as TEACHER" 200 SUCCESS GET "/api/v1/test-rbac/permission/exam-create" "$TEACHER_ACCESS"
assert_status_and_code "EXAM_CREATE as STUDENT" 403 FORBIDDEN GET "/api/v1/test-rbac/permission/exam-create" "$STUDENT_ACCESS"

assert_status_and_code "EXAM_READ as ADMIN" 200 SUCCESS GET "/api/v1/test-rbac/permission/exam-read" "$ADMIN_ACCESS"
assert_status_and_code "EXAM_READ as TEACHER" 200 SUCCESS GET "/api/v1/test-rbac/permission/exam-read" "$TEACHER_ACCESS"
assert_status_and_code "EXAM_READ as STUDENT" 200 SUCCESS GET "/api/v1/test-rbac/permission/exam-read" "$STUDENT_ACCESS"

assert_status_and_code "USER_DELETE as ADMIN" 200 SUCCESS GET "/api/v1/test-rbac/permission/user-delete" "$ADMIN_ACCESS"
assert_status_and_code "USER_DELETE as TEACHER" 403 FORBIDDEN GET "/api/v1/test-rbac/permission/user-delete" "$TEACHER_ACCESS"
assert_status_and_code "USER_DELETE as STUDENT" 403 FORBIDDEN GET "/api/v1/test-rbac/permission/user-delete" "$STUDENT_ACCESS"

echo "=== 5. Checking /api/v1/users (ADMIN only) & /api/v1/auth/me ==="
USERS_RAW=$(http_call GET "/api/v1/users?keyword=e&page=0&size=10&sortBy=createdAt&sortDir=DESC" "$ADMIN_ACCESS")
USERS_STATUS=$(printf '%s\n' "$USERS_RAW" | head -n1)
USERS_BODY=$(printf '%s\n' "$USERS_RAW" | tail -n +2)
[ "$USERS_STATUS" = "200" ] || fail "GET /api/v1/users as ADMIN expected 200, got $USERS_STATUS | body=$USERS_BODY"
python3 -c '
import json, sys
items = ((json.loads(sys.argv[1]).get("data") or {}).get("items") or [])
if len(items) < 2:
    raise SystemExit(f"expected >=2 users matching LIKE e, got {len(items)}")
' "$USERS_BODY"
log_pass "GET /api/v1/users search LIKE + pagination + sort as ADMIN"

assert_status_and_code "GET /api/v1/users as TEACHER blocked" 403 FORBIDDEN GET "/api/v1/users" "$TEACHER_ACCESS"
assert_status_and_code "GET /api/v1/users as STUDENT blocked" 403 FORBIDDEN GET "/api/v1/users" "$STUDENT_ACCESS"

assert_status_and_code "GET /api/v1/auth/me as STUDENT" 200 SUCCESS GET "/api/v1/auth/me" "$STUDENT_ACCESS"
assert_status_and_code "PUT /api/v1/auth/me as STUDENT" 200 SUCCESS PUT "/api/v1/auth/me" "$STUDENT_ACCESS" '{"fullName":"Updated Student"}'
assert_status_and_code "Restore student fullName via PUT /api/v1/auth/me" 200 SUCCESS PUT "/api/v1/auth/me" "$STUDENT_ACCESS" '{"fullName":"Demo Student"}'

echo "=== 6. Checking GlobalExceptionHandler Endpoints ==="
assert_status_and_code "ResourceNotFoundException -> 404" 404 RESOURCE_NOT_FOUND GET "/api/v1/test-rbac/error/not-found" "$STUDENT_ACCESS"
assert_status_and_code "AppException(CONFLICT) -> 409" 409 CONFLICT GET "/api/v1/test-rbac/error/business" "$STUDENT_ACCESS"

VAL_RAW=$(http_call POST "/api/v1/test-rbac/error/validation" "$STUDENT_ACCESS" '{}')
VAL_STATUS=$(printf '%s\n' "$VAL_RAW" | head -n1)
VAL_BODY=$(printf '%s\n' "$VAL_RAW" | tail -n +2)
[ "$VAL_STATUS" = "400" ] || fail "Validation error expected 400, got $VAL_STATUS | body=$VAL_BODY"
python3 -c '
import json, sys
payload = json.loads(sys.argv[1])
if payload.get("code") != "VALIDATION_ERROR" or len(payload.get("errors") or []) < 2:
    raise SystemExit(f"unexpected validation payload: {sys.argv[1]}")
' "$VAL_BODY"
log_pass "Validation exception -> 400 VALIDATION_ERROR with field errors"

UNEXP_RAW=$(http_call GET "/api/v1/test-rbac/error/unexpected" "$STUDENT_ACCESS")
UNEXP_STATUS=$(printf '%s\n' "$UNEXP_RAW" | head -n1)
UNEXP_BODY=$(printf '%s\n' "$UNEXP_RAW" | tail -n +2)
[ "$UNEXP_STATUS" = "500" ] || fail "Unexpected error expected 500, got $UNEXP_STATUS | body=$UNEXP_BODY"
python3 -c '
import json, sys
payload = json.loads(sys.argv[1])
actual_code = payload.get("code")
if actual_code != "INTERNAL_ERROR":
    raise SystemExit(f"expected INTERNAL_ERROR, got {actual_code}")
if "Sensitive internal error detail" in sys.argv[1]:
    raise SystemExit("internal exception message leaked to client")
' "$UNEXP_BODY"
log_pass "Unexpected RuntimeException -> 500 INTERNAL_ERROR without leaking details"

echo "=== 7. Checking Refresh Rotation & Logout Blacklist ==="
REF_RAW=$(http_call POST "/api/v1/auth/refresh" "" "{\"refreshToken\":\"$STUDENT_REFRESH\"}")
REF_STATUS=$(printf '%s\n' "$REF_RAW" | head -n1)
REF_BODY=$(printf '%s\n' "$REF_RAW" | tail -n +2)
[ "$REF_STATUS" = "200" ] || fail "POST /api/v1/auth/refresh expected 200, got $REF_STATUS | body=$REF_BODY"
mapfile -t ROTATED < <(python3 -c '
import json, sys
data = (json.loads(sys.argv[1]).get("data") or {})
print(data["accessToken"])
print(data["refreshToken"])
' "$REF_BODY")
STUDENT_ACCESS_2="${ROTATED[0]}"
STUDENT_REFRESH_2="${ROTATED[1]}"
log_pass "Refresh token rotation succeeded"

assert_status_and_code "Reusing rotated old refresh token fails" 401 AUTH_INVALID_TOKEN POST "/api/v1/auth/refresh" "" "{\"refreshToken\":\"$STUDENT_REFRESH\"}"
assert_status_and_code "Logout student rotated tokens" 200 SUCCESS POST "/api/v1/auth/logout" "$STUDENT_ACCESS_2" "{\"refreshToken\":\"$STUDENT_REFRESH_2\"}"
assert_status_and_code "Blacklisted access token rejected on /auth/me" 401 AUTH_INVALID_TOKEN GET "/api/v1/auth/me" "$STUDENT_ACCESS_2"
assert_status_and_code "Revoked refresh token rejected on /auth/refresh" 401 AUTH_INVALID_TOKEN POST "/api/v1/auth/refresh" "" "{\"refreshToken\":\"$STUDENT_REFRESH_2\"}"

echo "=== 8. Checking 5-Fail 30-Min Lockout, Unlock, Token Cutoff & Logout Ownership ==="
CREATE_RAW=$(http_call POST "/api/v1/users" "$ADMIN_ACCESS" '{"username":"locktest","email":"locktest@exam.local","password":"LockTest@123","fullName":"Lock Test User","role":"STUDENT"}')
CREATE_STATUS=$(printf '%s\n' "$CREATE_RAW" | head -n1)
CREATE_BODY=$(printf '%s\n' "$CREATE_RAW" | tail -n +2)
[ "$CREATE_STATUS" = "201" ] || fail "Create temporary user locktest expected 201, got $CREATE_STATUS | body=$CREATE_BODY"
LOCKTEST_ID=$(python3 -c '
import json, sys
print((json.loads(sys.argv[1]).get("data") or {})["id"])
' "$CREATE_BODY")
log_pass "Created temporary user locktest ($LOCKTEST_ID)"

for attempt in 1 2 3 4; do
  assert_status_and_code "Failed login attempt $attempt/5" 401 AUTH_INVALID_CREDENTIALS POST "/api/v1/auth/login" "" '{"identifier":"locktest","password":"wrong"}'
done
assert_status_and_code "5th failed login locks account for 30m" 423 AUTH_ACCOUNT_TEMPORARILY_LOCKED POST "/api/v1/auth/login" "" '{"identifier":"locktest","password":"wrong"}'
assert_status_and_code "Correct password still blocked while temporarily locked" 423 AUTH_ACCOUNT_TEMPORARILY_LOCKED POST "/api/v1/auth/login" "" '{"identifier":"locktest","password":"LockTest@123"}'

assert_status_and_code "Admin unlocks locktest early" 200 SUCCESS POST "/api/v1/users/$LOCKTEST_ID/unlock" "$ADMIN_ACCESS"
mapfile -t LOCK_TOKENS_1 < <(login_and_extract locktest "LockTest@123" STUDENT)
LOCK_ACCESS_1="${LOCK_TOKENS_1[0]}"
LOCK_REFRESH_1="${LOCK_TOKENS_1[1]}"
log_pass "Unlocked user locktest logged in successfully"

assert_status_and_code "locktest attempts to revoke teacher refresh token on logout (ignored)" 200 SUCCESS POST "/api/v1/auth/logout" "$LOCK_ACCESS_1" "{\"refreshToken\":\"$TEACHER_REFRESH\"}"
TREF_RAW=$(http_call POST "/api/v1/auth/refresh" "" "{\"refreshToken\":\"$TEACHER_REFRESH\"}")
TREF_STATUS=$(printf '%s\n' "$TREF_RAW" | head -n1)
TREF_BODY=$(printf '%s\n' "$TREF_RAW" | tail -n +2)
[ "$TREF_STATUS" = "200" ] || fail "Teacher refresh token should remain valid after cross-user logout attempt, got $TREF_STATUS | body=$TREF_BODY"
mapfile -t TEACHER_ROTATED < <(python3 -c '
import json, sys
data = (json.loads(sys.argv[1]).get("data") or {})
print(data["accessToken"])
print(data["refreshToken"])
' "$TREF_BODY")
TEACHER_ACCESS="${TEACHER_ROTATED[0]}"
TEACHER_REFRESH="${TEACHER_ROTATED[1]}"
log_pass "Logout ownership enforced (teacher refresh token unaffected)"

mapfile -t LOCK_TOKENS_2 < <(login_and_extract locktest "LockTest@123" STUDENT)
LOCK_ACCESS_2="${LOCK_TOKENS_2[0]}"
assert_status_and_code "locktest changes password" 200 SUCCESS PATCH "/api/v1/auth/me/password" "$LOCK_ACCESS_2" '{"currentPassword":"LockTest@123","newPassword":"LockTest@456"}'
assert_status_and_code "Old access token rejected immediately after password change" 401 AUTH_INVALID_TOKEN GET "/api/v1/auth/me" "$LOCK_ACCESS_2"

mapfile -t LOCK_TOKENS_3 < <(login_and_extract locktest "LockTest@456" STUDENT)
LOCK_ACCESS_3="${LOCK_TOKENS_3[0]}"
assert_status_and_code "New access token after password change works" 200 SUCCESS GET "/api/v1/auth/me" "$LOCK_ACCESS_3"

assert_status_and_code "Delete temporary user locktest" 200 SUCCESS DELETE "/api/v1/users/$LOCKTEST_ID" "$ADMIN_ACCESS"

assert_status_and_code "Cleanup logout admin" 200 SUCCESS POST "/api/v1/auth/logout" "$ADMIN_ACCESS" "{\"refreshToken\":\"$ADMIN_REFRESH\"}"
assert_status_and_code "Cleanup logout teacher" 200 SUCCESS POST "/api/v1/auth/logout" "$TEACHER_ACCESS" "{\"refreshToken\":\"$TEACHER_REFRESH\"}"

printf '\nALL %d API & SWAGGER CHECKS PASSED!\n' "$PASS_COUNT"
