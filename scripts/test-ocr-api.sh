#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
MOCK_AI_PORT="${MOCK_AI_PORT:-18001}"
AI_API_KEY="${AI_SERVICE_CLIENT_API_KEY:-${AI_SERVICE_API_KEY:-change-me-client-key}}"
WEBHOOK_SECRET="${AI_SERVICE_WEBHOOK_SECRET:-exam-ocr-webhook-secret-change-in-production}"
SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
EXAMPLE_JSON="${EXAMPLE_JSON:-$(cd "$SCRIPT_DIR/../.." && pwd)/App/schema/exam.example.json}"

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
    code=$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/actuator/health" || true)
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

# Tạo PDF mẫu
python3 - "$TMP_DIR" <<'PY'
import pathlib, sys
d = pathlib.Path(sys.argv[1])
(d / "DeThiThu2025.pdf").write_bytes(b"%PDF-1.7\n1 0 obj\n<< /Type /Catalog >>\nendobj\n%%EOF\n")
PY

# Khởi động mock AI Service tuân thủ 100% hợp đồng API + Webhook HMAC-SHA256 của ai-service
python3 - "$MOCK_AI_PORT" "$AI_API_KEY" "$WEBHOOK_SECRET" "$BASE_URL" "$EXAMPLE_JSON" "$TMP_DIR/mock-ai.log" <<'PY' &
import hashlib, hmac, http.server, json, pathlib, sys, threading, time, urllib.request, uuid

port = int(sys.argv[1])
expected_key = sys.argv[2]
webhook_secret = sys.argv[3]
backend_url = sys.argv[4].rstrip("/")
example_exam = json.loads(pathlib.Path(sys.argv[5]).read_text(encoding="utf-8"))
log_path = pathlib.Path(sys.argv[6])

PNG_BYTES = b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x02\x00\x00\x00\x90wS\xde"
JOBS = {}

def sign(body: bytes) -> str:
    return "sha256=" + hmac.new(webhook_secret.encode("utf-8"), body, hashlib.sha256).hexdigest()

class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        with log_path.open("a") as f:
            f.write((fmt % args) + "\n")

    def _auth_ok(self) -> bool:
        if self.headers.get("X-API-Key") != expected_key:
            self.send_response(401)
            self.end_headers()
            self.wfile.write(b'{"detail":"Invalid API key"}')
            return False
        return True

    def do_GET(self):
        if not self._auth_ok():
            return
        if self.path.startswith("/api/v1/catalog/services/ocr"):
            body = json.dumps({
                "service_code": "ocr",
                "name": "Trích xuất đề thi (OCR)",
                "description": "Chuyển đổi PDF đề thi thành JSON có cấu trúc",
                "supports_sync": True,
                "supports_async": True,
                "input_modes": ["file_url", "file_base64"],
                "default_option_code": "standard",
                "options": [
                    {
                        "code": "fast",
                        "name": "Nhanh (Tiết kiệm)",
                        "description": "Tốc độ cao",
                        "tier": "fast",
                        "is_default": False,
                        "display_order": 0
                    },
                    {
                        "code": "standard",
                        "name": "Tiêu chuẩn",
                        "description": "Cân bằng tốc độ và độ chính xác",
                        "tier": "standard",
                        "is_default": True,
                        "display_order": 1
                    }
                ]
            }).encode("utf-8")
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(body)
            return

        if "/images/" in self.path:
            self.send_response(200)
            self.send_header("Content-Type", "image/png")
            self.send_header("Content-Length", str(len(PNG_BYTES)))
            self.end_headers()
            self.wfile.write(PNG_BYTES)
            return

        if self.path.startswith("/api/v1/jobs/"):
            job_id = self.path.split("/api/v1/jobs/")[1].split("?")[0]
            job = JOBS.get(job_id)
            if not job:
                self.send_response(404)
                self.end_headers()
                return
            self.send_response(200)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(json.dumps(job).encode("utf-8"))
            return

        self.send_response(404)
        self.end_headers()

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

    def do_POST(self):
        if not self._auth_ok():
            return
        payload = json.loads(self._read_body().decode("utf-8"))
        file_url = (payload.get("input") or {}).get("file_url")
        # Tải thật file PDF từ MinIO Presigned URL do backend cấp!
        with urllib.request.urlopen(file_url, timeout=10) as resp:
            pdf_bytes = resp.read()
            assert pdf_bytes.startswith(b"%PDF-"), f"Invalid PDF downloaded from MinIO: {pdf_bytes[:16]!r}"

        ai_job_id = str(uuid.uuid4())
        ext_id = payload.get("external_id")
        output = {
            "exam": example_exam,
            "artifacts": {"images": [f"jobs/{ai_job_id}/images/p1_fig1.png"]},
            "schema_errors": []
        }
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
        JOBS[ai_job_id] = {
            **job_resp,
            "status": "succeeded",
            "output": output,
            "input_tokens": 1500,
            "output_tokens": 900,
            "cost_usd": "0.0032",
            "duration_ms": 1234,
        }

        self.send_response(202)
        self.send_header("Content-Type", "application/json")
        self.end_headers()
        self.wfile.write(json.dumps(job_resp).encode("utf-8"))

        # Gửi callback webhook HMAC-SHA256 bất đồng bộ về backend sau 0.4s
        def send_webhook():
            time.sleep(0.4)
            wh_payload = {
                "event": "job.completed",
                "job_id": ai_job_id,
                "external_id": ext_id,
                "service_code": "ocr",
                "pipeline_type": "llm",
                "model": "gemini-2.5-flash",
                "status": "succeeded",
                "output": output,
                "error": None,
                "usage": {
                    "input_tokens": 1500,
                    "output_tokens": 900,
                    "cached_tokens": 200,
                    "credits": "0",
                    "cost_usd": "0.0032",
                    "usage_meta": {"pages": 4, "figures_cropped": 1},
                    "duration_ms": 1234,
                },
            }
            raw = json.dumps(wh_payload, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
            req = urllib.request.Request(
                f"{backend_url}/api/v1/webhooks/ai-service",
                data=raw,
                method="POST",
                headers={
                    "Content-Type": "application/json",
                    "X-Webhook-Event": "job.completed",
                    "X-Job-Id": ai_job_id,
                    "X-Webhook-Signature": sign(raw),
                },
            )
            with urllib.request.urlopen(req, timeout=10) as r:
                assert r.status == 200

        threading.Thread(target=send_webhook, daemon=True).start()

server = http.server.ThreadingHTTPServer(("127.0.0.1", port), Handler)
server.serve_forever()
PY
MOCK_PID=$!
sleep 0.5

echo "=== 0. Waiting for backend at $BASE_URL ==="
wait_for_server
log_pass "Backend is ready at $BASE_URL (mock AI service on :$MOCK_AI_PORT)"

TEACHER_TOKEN=$(curl -s -S -X POST "$BASE_URL/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"identifier":"teacher","password":"teacher"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')
STUDENT_TOKEN=$(curl -s -S -X POST "$BASE_URL/api/v1/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"identifier":"student","password":"student"}' | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])')
log_pass "Logged in teacher & student"

echo "=== 1. Check RBAC & List OCR Configs from AI Service ==="
STU_CODE=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $STUDENT_TOKEN" "$BASE_URL/api/v1/ocr/configs")
[ "$STU_CODE" = "403" ] || fail "Student accessing /ocr/configs expected 403, got $STU_CODE"

CFG_RESP=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/ocr/configs")
python3 -c 'import json,sys; items=json.loads(sys.argv[1])["data"]; assert len(items)==2 and items[1]["code"]=="standard" and "model" not in items[1] and "pipeline_type" not in items[1]' "$CFG_RESP"
CAT_RESP=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/ocr/catalog")
python3 -c 'import json,sys; cat=json.loads(sys.argv[1])["data"]; assert cat["service_code"]=="ocr" and cat["default_option_code"]=="standard" and len(cat["options"])==2' "$CAT_RESP"
log_pass "RBAC verified (student 403) & fetched clean OCR Client Service Catalog from AI Service"

echo "=== 2. Check Invalid Webhook Signature Rejected (HTTP 401) ==="
BAD_WH=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE_URL/api/v1/webhooks/ai-service" \
  -H "Content-Type: application/json" \
  -H "X-Webhook-Signature: sha256=invalid" \
  -d '{"event":"job.completed"}')
[ "$BAD_WH" = "401" ] || fail "Invalid webhook signature expected 401, got $BAD_WH"
log_pass "Rejected tampered webhook signature (HTTP 401)"

echo "=== 3. Upload PDF & Submit Async OCR Job (autoImport=true) ==="
UP_RAW=$(curl -s -S -w '\n%{http_code}' -X POST "$BASE_URL/api/v1/ocr/jobs/upload?configCode=standard&autoImport=true" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -F "file=@$TMP_DIR/DeThiThu2025.pdf;type=application/pdf")
UP_CODE="${UP_RAW##*$'\n'}"
UP_BODY="${UP_RAW%$'\n'*}"
[ "$UP_CODE" = "202" ] || fail "Upload & submit OCR expected 202, got $UP_CODE | $UP_BODY"

read -r OCR_JOB_ID SOURCE_FILE_ID <<< "$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; print(d["id"], d["sourceFileId"])' "$UP_BODY")"
log_pass "Uploaded PDF to MinIO and queued OCR job (ocrJobId=$OCR_JOB_ID)"

echo "=== 4. Wait for Signed Webhook Callback & Auto-Import into Draft Exam ==="
IMPORTED_EXAM_ID=""
for _ in $(seq 1 20); do
  JOB_BODY=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/ocr/jobs/$OCR_JOB_ID")
  STATUS=$(python3 -c 'import json,sys; print(json.loads(sys.argv[1])["data"]["status"])' "$JOB_BODY")
  IMPORTED_EXAM_ID=$(python3 -c 'import json,sys; print(json.loads(sys.argv[1])["data"].get("importedExamId") or "")' "$JOB_BODY")
  if [ "$STATUS" = "SUCCEEDED" ] && [ -n "$IMPORTED_EXAM_ID" ]; then
    break
  fi
  sleep 0.3
done
[ -n "$IMPORTED_EXAM_ID" ] || fail "Expected webhook + autoImport to produce importedExamId, last body=$JOB_BODY"
log_pass "HMAC-SHA256 webhook received, OCR job SUCCEEDED, auto-imported into Draft Exam ($IMPORTED_EXAM_ID)"

echo "=== 5. Verify Imported Exam Structure, 7 Questions & Cropped Image Saved in MinIO ==="
EXAM_FULL=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/exams/$IMPORTED_EXAM_ID/full")
CROPPED_IMG_URL=$(python3 -c '
import json, sys
d = json.loads(sys.argv[1])["data"]
assert d["title"] == "ĐỀ THI THỬ TỐT NGHIỆP THPT 2025", d["title"]
assert d["status"] == "DRAFT", d["status"]
assert d["totalQuestions"] == 7, d["totalQuestions"]
assert len(d["sections"]) == 4, len(d["sections"])
img = d["sections"][0]["items"][1]["questionGroup"]["introduction"][1]
assert img["type"] == "image" and img["fileId"] and img["resolvedUrl"].startswith("http"), img
print(img["resolvedUrl"])
' "$EXAM_FULL")
curl -s -S -f -o /dev/null "$CROPPED_IMG_URL"
log_pass "Verified imported Exam (4 sections, 7 questions) & cropped figure downloads from MinIO!"

echo "=== 6. Cleanup OCR Test Data ==="
curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/ocr/jobs/$OCR_JOB_ID" \
  -H "Authorization: Bearer $TEACHER_TOKEN" | grep -q '^200$' || fail "Delete OCR job failed"
curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/exams/$IMPORTED_EXAM_ID" \
  -H "Authorization: Bearer $TEACHER_TOKEN" | grep -q '^200$' || fail "Delete imported exam failed"
curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/files/$SOURCE_FILE_ID" \
  -H "Authorization: Bearer $TEACHER_TOKEN" | grep -q '^200$' || fail "Delete source PDF failed"
log_pass "Cleaned up OCR job, imported exam, and source PDF"

echo ""
echo "ALL $PASS_COUNT OCR INTEGRATION CHECKS PASSED!"
