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

login_token() {
  local username="$1"
  local password="$2"
  local resp
  resp=$(curl -s -S -X POST "$BASE_URL/api/v1/auth/login" \
    -H "Content-Type: application/json" \
    -d "{\"identifier\":\"$username\",\"password\":\"$password\"}")

  python3 -c '
import json, sys
data = json.loads(sys.argv[1])
token = (data.get("data") or {}).get("accessToken")
if not token:
    raise SystemExit(f"Login failed: {sys.argv[1]}")
print(token)
' "$resp"
}

TMP_DIR=$(mktemp -d)
trap 'rm -rf "$TMP_DIR"' EXIT

# Tạo file PDF mẫu và PNG mẫu hợp lệ (đúng magic bytes)
python3 - "$TMP_DIR" <<'PY'
import pathlib, sys
d = pathlib.Path(sys.argv[1])
(d / "Đề thi Toán 2026.pdf").write_bytes(b"%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n")
(d / "presigned-exam.pdf").write_bytes(b"%PDF-1.7\n% presigned upload payload\n%%EOF\n")
(d / "avatar.png").write_bytes(b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x02\x00\x00\x00\x90wS\xde")
(d / "fake.pdf").write_bytes(b"<html>not a real pdf</html>")
PY

PDF_FILE="$TMP_DIR/Đề thi Toán 2026.pdf"
PRESIGN_PDF="$TMP_DIR/presigned-exam.pdf"
PNG_FILE="$TMP_DIR/avatar.png"
FAKE_PDF="$TMP_DIR/fake.pdf"
EXPECTED_PDF_SHA=$(sha256sum "$PDF_FILE" | awk '{print $1}')
EXPECTED_PRESIGN_SHA=$(sha256sum "$PRESIGN_PDF" | awk '{print $1}')

echo "=== 0. Waiting for server at $BASE_URL ==="
wait_for_server
log_pass "Server is ready at $BASE_URL"

echo "=== 1. Logging in demo accounts ==="
TEACHER_TOKEN=$(login_token "teacher" "teacher")
STUDENT_TOKEN=$(login_token "student" "student")
ADMIN_TOKEN=$(login_token "admin" "admin")
log_pass "Logged in teacher, student, admin"

echo "=== 2. Direct Multipart Upload (TEACHER -> EXAM_DOCUMENT) ==="
UPLOAD_RESP=$(curl -s -S -w '\n%{http_code}' -X POST "$BASE_URL/api/v1/files/upload?category=EXAM_DOCUMENT&visibility=PRIVATE" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -F "file=@$PDF_FILE;type=application/pdf")
UPLOAD_CODE=$(printf '%s\n' "$UPLOAD_RESP" | tail -n1)
UPLOAD_BODY=$(printf '%s\n' "$UPLOAD_RESP" | sed '$d')
[ "$UPLOAD_CODE" = "201" ] || fail "Direct upload expected 201, got $UPLOAD_CODE | $UPLOAD_BODY"

FILE_ID=$(python3 -c '
import json, sys
payload = json.loads(sys.argv[1])
data = payload["data"]
assert data["status"] == "ACTIVE", data
assert data["checksumSha256"] == sys.argv[2], (data["checksumSha256"], sys.argv[2])
print(data["id"])
' "$UPLOAD_BODY" "$EXPECTED_PDF_SHA")
log_pass "Direct upload PDF succeeded (id=$FILE_ID, sha256 matched)"

echo "=== 3. Magic Bytes Rejection (spoofed PDF) ==="
FAKE_CODE=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE_URL/api/v1/files/upload?category=EXAM_DOCUMENT" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -F "file=@$FAKE_PDF;type=application/pdf")
[ "$FAKE_CODE" = "415" ] || fail "Spoofed PDF expected 415, got $FAKE_CODE"
log_pass "Rejected spoofed PDF with mismatched magic bytes (HTTP 415)"

echo "=== 4. Presigned GET Download & SHA-256 Verification ==="
PRESIGN_DL_RESP=$(curl -s -S -H "Authorization: Bearer $TEACHER_TOKEN" \
  "$BASE_URL/api/v1/files/$FILE_ID/presign-download?inline=false")
DOWNLOAD_URL=$(python3 -c '
import json, sys
data = json.loads(sys.argv[1])["data"]
print(data["downloadUrl"])
' "$PRESIGN_DL_RESP")
curl -s -S -f -o "$TMP_DIR/downloaded-presign.pdf" "$DOWNLOAD_URL"
ACTUAL_PRESIGN_DL_SHA=$(sha256sum "$TMP_DIR/downloaded-presign.pdf" | awk '{print $1}')
[ "$ACTUAL_PRESIGN_DL_SHA" = "$EXPECTED_PDF_SHA" ] || fail "Presigned download SHA-256 mismatch"
log_pass "Downloaded directly from MinIO via Presigned GET URL (sha256 matched)"

echo "=== 5. Proxy Streaming Download & Content-Disposition ==="
PROXY_HEADERS="$TMP_DIR/proxy-headers.txt"
curl -s -S -f -D "$PROXY_HEADERS" -o "$TMP_DIR/downloaded-proxy.pdf" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  "$BASE_URL/api/v1/files/$FILE_ID/download"
ACTUAL_PROXY_SHA=$(sha256sum "$TMP_DIR/downloaded-proxy.pdf" | awk '{print $1}')
[ "$ACTUAL_PROXY_SHA" = "$EXPECTED_PDF_SHA" ] || fail "Proxy download SHA-256 mismatch"
grep -iq "content-disposition: attachment" "$PROXY_HEADERS" || fail "Missing Content-Disposition attachment header"
log_pass "Downloaded via backend proxy streaming endpoint (sha256 + headers verified)"

echo "=== 6. Presigned PUT Upload + Confirm Flow ==="
PRESIGN_SIZE=$(wc -c < "$PRESIGN_PDF" | tr -d ' ')
PRESIGN_UP_RESP=$(curl -s -S -w '\n%{http_code}' -X POST "$BASE_URL/api/v1/files/presign-upload" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H "Content-Type: application/json" \
  -d "{\"filename\":\"presigned-exam.pdf\",\"contentType\":\"application/pdf\",\"sizeBytes\":$PRESIGN_SIZE,\"category\":\"EXAM_DOCUMENT\",\"visibility\":\"PUBLIC\"}")
PRESIGN_UP_CODE=$(printf '%s\n' "$PRESIGN_UP_RESP" | tail -n1)
PRESIGN_UP_BODY=$(printf '%s\n' "$PRESIGN_UP_RESP" | sed '$d')
[ "$PRESIGN_UP_CODE" = "201" ] || fail "Presign upload expected 201, got $PRESIGN_UP_CODE | $PRESIGN_UP_BODY"

read -r PRESIGN_FILE_ID PUT_URL < <(python3 -c '
import json, sys
d = json.loads(sys.argv[1])["data"]
print(d["fileId"], d["uploadUrl"])
' "$PRESIGN_UP_BODY")

PUT_STATUS=$(curl -s -S -o /dev/null -w '%{http_code}' -X PUT "$PUT_URL" \
  -H "Content-Type: application/pdf" \
  --data-binary "@$PRESIGN_PDF")
[ "$PUT_STATUS" = "200" ] || fail "Direct PUT to MinIO expected 200, got $PUT_STATUS"

CONFIRM_RESP=$(curl -s -S -w '\n%{http_code}' -X POST "$BASE_URL/api/v1/files/$PRESIGN_FILE_ID/confirm" \
  -H "Authorization: Bearer $TEACHER_TOKEN")
CONFIRM_CODE=$(printf '%s\n' "$CONFIRM_RESP" | tail -n1)
CONFIRM_BODY=$(printf '%s\n' "$CONFIRM_RESP" | sed '$d')
[ "$CONFIRM_CODE" = "200" ] || fail "Confirm upload expected 200, got $CONFIRM_CODE | $CONFIRM_BODY"
python3 -c '
import json, sys
d = json.loads(sys.argv[1])["data"]
assert d["status"] == "ACTIVE", d
assert d["etag"], d
' "$CONFIRM_BODY"

curl -s -S -f -o "$TMP_DIR/confirmed-dl.pdf" \
  -H "Authorization: Bearer $STUDENT_TOKEN" \
  "$BASE_URL/api/v1/files/$PRESIGN_FILE_ID/download"
ACTUAL_CONFIRMED_SHA=$(sha256sum "$TMP_DIR/confirmed-dl.pdf" | awk '{print $1}')
[ "$ACTUAL_CONFIRMED_SHA" = "$EXPECTED_PRESIGN_SHA" ] || fail "Confirmed file download SHA-256 mismatch"
log_pass "Presigned PUT -> MinIO -> Confirm -> Public read by student succeeded"

echo "=== 7. RBAC & Ownership Checks ==="
STUDENT_EXAM_CODE=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE_URL/api/v1/files/upload?category=EXAM_DOCUMENT" \
  -H "Authorization: Bearer $STUDENT_TOKEN" \
  -F "file=@$PDF_FILE;type=application/pdf")
[ "$STUDENT_EXAM_CODE" = "403" ] || fail "Student uploading EXAM_DOCUMENT expected 403, got $STUDENT_EXAM_CODE"
log_pass "Student blocked from uploading EXAM_DOCUMENT (HTTP 403)"

STUDENT_AVATAR_RESP=$(curl -s -S -w '\n%{http_code}' -X POST "$BASE_URL/api/v1/files/upload?category=USER_AVATAR" \
  -H "Authorization: Bearer $STUDENT_TOKEN" \
  -F "file=@$PNG_FILE;type=image/png")
STUDENT_AVATAR_CODE=$(printf '%s\n' "$STUDENT_AVATAR_RESP" | tail -n1)
STUDENT_AVATAR_BODY=$(printf '%s\n' "$STUDENT_AVATAR_RESP" | sed '$d')
[ "$STUDENT_AVATAR_CODE" = "201" ] || fail "Student uploading USER_AVATAR expected 201, got $STUDENT_AVATAR_CODE | $STUDENT_AVATAR_BODY"
AVATAR_ID=$(python3 -c 'import json, sys; print(json.loads(sys.argv[1])["data"]["id"])' "$STUDENT_AVATAR_BODY")
log_pass "Student uploaded USER_AVATAR successfully (id=$AVATAR_ID)"

STUDENT_PRIVATE_READ=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $STUDENT_TOKEN" \
  "$BASE_URL/api/v1/files/$FILE_ID")
[ "$STUDENT_PRIVATE_READ" = "403" ] || fail "Student reading teacher private file expected 403, got $STUDENT_PRIVATE_READ"

STUDENT_DELETE_TEACHER=$(curl -s -o /dev/null -w '%{http_code}' -X DELETE -H "Authorization: Bearer $STUDENT_TOKEN" \
  "$BASE_URL/api/v1/files/$FILE_ID")
[ "$STUDENT_DELETE_TEACHER" = "403" ] || fail "Student deleting teacher file expected 403, got $STUDENT_DELETE_TEACHER"

ADMIN_READ_PRIVATE=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $ADMIN_TOKEN" \
  "$BASE_URL/api/v1/files/$FILE_ID")
[ "$ADMIN_READ_PRIVATE" = "200" ] || fail "Admin reading teacher private file expected 200, got $ADMIN_READ_PRIVATE"
log_pass "RBAC ownership checks passed (student blocked on private/delete, admin allowed)"

echo "=== 8. Search & Delete Cleanup ==="
LIST_CODE=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TEACHER_TOKEN" \
  "$BASE_URL/api/v1/files?category=EXAM_DOCUMENT&page=0&size=10")
[ "$LIST_CODE" = "200" ] || fail "Search files expected 200, got $LIST_CODE"

for DEL_ID in "$FILE_ID" "$PRESIGN_FILE_ID" "$AVATAR_ID"; do
  DEL_CODE=$(curl -s -o /dev/null -w '%{http_code}' -X DELETE -H "Authorization: Bearer $ADMIN_TOKEN" \
    "$BASE_URL/api/v1/files/$DEL_ID")
  [ "$DEL_CODE" = "200" ] || fail "Delete file $DEL_ID expected 200, got $DEL_CODE"
done

AFTER_DEL_CODE=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TEACHER_TOKEN" \
  "$BASE_URL/api/v1/files/$FILE_ID")
[ "$AFTER_DEL_CODE" = "404" ] || fail "Reading deleted file expected 404, got $AFTER_DEL_CODE"
log_pass "Search, delete and post-delete 404 verification passed"

echo ""
echo "ALL $PASS_COUNT STORAGE API CHECKS PASSED!"
