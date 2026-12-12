#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
MOCK_AI_PORT="${MOCK_AI_PORT:-18001}"
AI_API_KEY="${AI_SERVICE_API_KEY:-change-me-admin-key}"
WEBHOOK_SECRET="${AI_SERVICE_WEBHOOK_SECRET:-exam-ocr-webhook-secret-change-in-production}"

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

TMP_DIR=$(mktemp -d)
MOCK_PID=""
cleanup() {
  if [ -n "$MOCK_PID" ]; then
    kill "$MOCK_PID" 2>/dev/null || true
    wait "$MOCK_PID" 2>/dev/null || true
  fi
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

python3 - "$TMP_DIR" <<'PY'
import pathlib, sys
d = pathlib.Path(sys.argv[1])
(d / "sample.pdf").write_bytes(b"%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n")
PY

# Mock AI Service hỗ trợ:
# 1) POST /api/v1/services/ocr/jobs bình thường (202)
# 2) config_code="simulate-timeout-after-accept": lưu job vào JOBS rồi trả 504 (mô phỏng timeout sau khi AI đã nhận)
# 3) GET /api/v1/jobs?service_code=ocr&external_id=... để Outbox Handler kiểm tra idempotency khi retry
# 4) GET /_stats để script kiểm tra số lần POST thực tế cho mỗi external_id == 1
python3 - "$MOCK_AI_PORT" "$AI_API_KEY" "$TMP_DIR/mock-outbox-ai.log" <<'PY' &
import http.server, json, pathlib, sys, urllib.parse, urllib.request, uuid

port = int(sys.argv[1])
expected_key = sys.argv[2]
log_path = pathlib.Path(sys.argv[3])

JOBS_BY_EXT = {}
POST_COUNTS = {}

class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        with log_path.open("a") as f:
            f.write((fmt % args) + "\n")

    def _read_body(self) -> bytes:
        te = (self.headers.get("Transfer-Encoding") or "").lower()
        if "chunked" in te:
            chunks = []
            while True:
                line = self.rfile.readline().strip()
                if not line:
                    break
                size = int(line.split(b";")[0], 16)
                if size == 0:
                    self.rfile.readline()
                    break
                chunks.append(self.rfile.read(size))
                self.rfile.readline()
            return b"".join(chunks)
        length = int(self.headers.get("Content-Length", "0"))
        return self.rfile.read(length)

    def do_GET(self):
        parsed = urllib.parse.urlparse(self.path)
        if parsed.path == "/_stats":
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(json.dumps({"post_counts": POST_COUNTS}).encode("utf-8"))
            return

        if self.headers.get("X-API-Key") != expected_key:
            self.send_response(401)
            self.end_headers()
            return

        if parsed.path == "/api/v1/jobs":
            qs = urllib.parse.parse_qs(parsed.query)
            ext_id = (qs.get("external_id") or [None])[0]
            job = JOBS_BY_EXT.get(ext_id)
            items = [job] if job else []
            body = json.dumps({"items": items, "total": len(items), "limit": 1, "offset": 0}).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(body)
            return

        self.send_response(404)
        self.end_headers()

    def do_POST(self):
        if self.headers.get("X-API-Key") != expected_key:
            self.send_response(401)
            self.end_headers()
            return

        payload = json.loads(self._read_body().decode("utf-8"))
        ext_id = payload.get("external_id")
        cfg = payload.get("config_code")
        POST_COUNTS[ext_id] = POST_COUNTS.get(ext_id, 0) + 1

        file_url = (payload.get("input") or {}).get("file_url")
        with urllib.request.urlopen(file_url, timeout=10) as resp:
            assert resp.read().startswith(b"%PDF-")

        ai_job_id = str(uuid.uuid4())
        job_resp = {
            "id": ai_job_id,
            "external_id": ext_id,
            "service_code": "ocr",
            "pipeline_type": "llm",
            "model": "gemini-2.5-flash",
            "status": "queued",
            "output": None,
            "input_tokens": 0,
            "output_tokens": 0,
            "cached_tokens": 0,
            "credits": "0",
            "cost_usd": "0",
            "usage_meta": {},
            "duration_ms": None,
            "error": None,
            "webhook_status": "pending",
        }
        JOBS_BY_EXT[ext_id] = job_resp

        if cfg == "simulate-timeout-after-accept":
            self.send_response(504)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(b'{"detail":"Simulated upstream gateway timeout after job accepted"}')
            return

        self.send_response(202)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(json.dumps(job_resp).encode("utf-8"))

server = http.server.ThreadingHTTPServer(("127.0.0.1", port), Handler)
server.serve_forever()
PY
MOCK_PID=$!
sleep 0.5

echo "=== 0. Waiting for backend at $BASE_URL ==="
wait_for_server
log_pass "Backend is ready at $BASE_URL (mock AI on :$MOCK_AI_PORT)"

ADMIN_TOKEN=$(curl -s -S -X POST "$BASE_URL/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"identifier":"admin","password":"admin"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')
TEACHER_TOKEN=$(curl -s -S -X POST "$BASE_URL/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"identifier":"teacher","password":"teacher"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')
STUDENT_TOKEN=$(curl -s -S -X POST "$BASE_URL/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"identifier":"student","password":"student"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')
log_pass "Logged in admin, teacher & student"

echo "=== 1. Check Outbox Admin RBAC (ADMIN 200, TEACHER/STUDENT 403) ==="
T_CODE=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/admin/outbox/stats")
S_CODE=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $STUDENT_TOKEN" "$BASE_URL/api/v1/admin/outbox/stats")
A_CODE=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $ADMIN_TOKEN" "$BASE_URL/api/v1/admin/outbox/stats")
[ "$T_CODE" = "403" ] || fail "Teacher /admin/outbox/stats expected 403, got $T_CODE"
[ "$S_CODE" = "403" ] || fail "Student /admin/outbox/stats expected 403, got $S_CODE"
[ "$A_CODE" = "200" ] || fail "Admin /admin/outbox/stats expected 200, got $A_CODE"
log_pass "Verified Outbox Admin RBAC (admin=200, teacher=403, student=403)"

echo "=== 2. Verify STORAGE_DELETE_OBJECT via Outbox (DB soft-delete -> Relay deletes on MinIO) ==="
FILE_ID=$(curl -s -S -f -X POST "$BASE_URL/api/v1/files/upload?category=EXAM_DOCUMENT&visibility=PRIVATE" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -F "file=@$TMP_DIR/sample.pdf;type=application/pdf" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["id"])')

PRESIGN_URL=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" \
  "$BASE_URL/api/v1/files/$FILE_ID/presign-download" | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["downloadUrl"])')

BEFORE_CODE=$(curl -s -o /dev/null -w '%{http_code}' "$PRESIGN_URL")
[ "$BEFORE_CODE" = "200" ] || fail "Expected MinIO object reachable (200) before delete, got $BEFORE_CODE"

DEL_CODE=$(curl -s -o /dev/null -w '%{http_code}' -X DELETE -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/files/$FILE_ID")
[ "$DEL_CODE" = "200" ] || fail "DELETE /api/v1/files/$FILE_ID expected 200, got $DEL_CODE"

OUTBOX_STATUS=""
for _ in $(seq 1 20); do
  OB=$(curl -s -S -f -H "Authorization: Bearer $ADMIN_TOKEN" \
    "$BASE_URL/api/v1/admin/outbox?eventType=STORAGE_DELETE_OBJECT&aggregateId=$FILE_ID")
  OUTBOX_STATUS=$(python3 -c 'import json,sys; c=json.loads(sys.argv[1])["data"]["items"]; print(c[0]["status"] if c else "")' "$OB")
  if [ "$OUTBOX_STATUS" = "PROCESSED" ]; then
    break
  fi
  sleep 0.3
done
[ "$OUTBOX_STATUS" = "PROCESSED" ] || fail "Expected STORAGE_DELETE_OBJECT outbox event PROCESSED, got '$OUTBOX_STATUS'"

AFTER_CODE=$(curl -s -o /dev/null -w '%{http_code}' "$PRESIGN_URL")
[ "$AFTER_CODE" = "404" ] || fail "Expected MinIO object physically deleted (404) after outbox relay, got $AFTER_CODE"
log_pass "STORAGE_DELETE_OBJECT relayed to PROCESSED & object physically removed from MinIO (200 -> 404)"

echo "=== 3. Verify OCR_JOB_DISPATCH Retry & Idempotency (504 after accept -> retry adopts existing aiJobId with 0 duplicate POSTs) ==="
UP_BODY=$(curl -s -S -f -X POST "$BASE_URL/api/v1/ocr/jobs/upload?configCode=simulate-timeout-after-accept&autoImport=false" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -F "file=@$TMP_DIR/sample.pdf;type=application/pdf")
read -r OCR_JOB_ID PDF_FILE_ID <<< "$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; print(d["id"], d["sourceFileId"])' "$UP_BODY")"

# Chờ Outbox Relay chạy lần 1 và gặp lỗi 504 -> retryCount >= 1, status = PENDING
OB_ID=""
for _ in $(seq 1 20); do
  OB=$(curl -s -S -f -H "Authorization: Bearer $ADMIN_TOKEN" \
    "$BASE_URL/api/v1/admin/outbox?eventType=OCR_JOB_DISPATCH&aggregateId=$OCR_JOB_ID")
  read -r OB_ID OB_STATUS OB_RETRIES <<< "$(python3 -c 'import json,sys; c=json.loads(sys.argv[1])["data"]["items"]; print(c[0]["id"], c[0]["status"], c[0]["retryCount"]) if c else print("", "", 0)' "$OB")"
  if [ -n "$OB_ID" ] && [ "$OB_RETRIES" -ge 1 ]; then
    break
  fi
  sleep 0.3
done
[ -n "$OB_ID" ] && [ "$OB_RETRIES" -ge 1 ] || fail "Expected failed first attempt (retryCount>=1), got id=$OB_ID status=$OB_STATUS retries=$OB_RETRIES"
log_pass "Attempt 1 captured 504 timeout into outbox_events (id=$OB_ID, status=$OB_STATUS, retryCount=$OB_RETRIES)"

# Admin kích hoạt retry ngay + relay-now -> handler phải kiểm tra external_id và nhận lại aiJobId mà KHÔNG POST lại!
curl -s -S -f -X POST -H "Authorization: Bearer $ADMIN_TOKEN" "$BASE_URL/api/v1/admin/outbox/$OB_ID/retry" > /dev/null
curl -s -S -f -X POST -H "Authorization: Bearer $ADMIN_TOKEN" "$BASE_URL/api/v1/admin/outbox/relay-now" > /dev/null

FINAL_OB_STATUS=""
for _ in $(seq 1 15); do
  OB=$(curl -s -S -f -H "Authorization: Bearer $ADMIN_TOKEN" \
    "$BASE_URL/api/v1/admin/outbox?eventType=OCR_JOB_DISPATCH&aggregateId=$OCR_JOB_ID")
  FINAL_OB_STATUS=$(python3 -c 'import json,sys; c=json.loads(sys.argv[1])["data"]["items"]; print(c[0]["status"] if c else "")' "$OB")
  if [ "$FINAL_OB_STATUS" = "PROCESSED" ]; then
    break
  fi
  sleep 0.3
done
[ "$FINAL_OB_STATUS" = "PROCESSED" ] || fail "Expected retried outbox event PROCESSED, got '$FINAL_OB_STATUS'"

JOB_DETAIL=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/ocr/jobs/$OCR_JOB_ID")
AI_JOB_ID=$(python3 -c 'import json,sys; print(json.loads(sys.argv[1])["data"].get("aiJobId") or "")' "$JOB_DETAIL")
[ -n "$AI_JOB_ID" ] || fail "Expected OcrJob to adopt remote aiJobId after idempotent retry, got $JOB_DETAIL"

STATS_JSON=$(curl -s -S -f "http://127.0.0.1:$MOCK_AI_PORT/_stats")
POST_COUNT=$(python3 -c 'import json,sys; print(json.loads(sys.argv[1])["post_counts"].get(sys.argv[2], 0))' "$STATS_JSON" "$OCR_JOB_ID")
[ "$POST_COUNT" = "1" ] || fail "Expected exactly 1 POST to AI service (idempotency), got $POST_COUNT"
log_pass "Idempotent retry adopted existing aiJobId=$AI_JOB_ID with POST count = 1 (zero duplicate LLM call!)"

echo "=== 4. Check Outbox Stats & Cleanup ==="
STATS_RESP=$(curl -s -S -f -H "Authorization: Bearer $ADMIN_TOKEN" "$BASE_URL/api/v1/admin/outbox/stats")
python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["processed"] >= 2, d' "$STATS_RESP"
log_pass "Outbox /stats reports processed events accurately"

curl -s -o /dev/null -X DELETE -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/ocr/jobs/$OCR_JOB_ID"
curl -s -o /dev/null -X DELETE -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/files/$PDF_FILE_ID"
log_pass "Cleaned up outbox test data"

echo ""
echo "ALL $PASS_COUNT OUTBOX INTEGRATION CHECKS PASSED!"
