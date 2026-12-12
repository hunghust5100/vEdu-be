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
token = (json.loads(sys.argv[1]).get("data") or {}).get("accessToken")
if not token:
    raise SystemExit(f"Login failed: {sys.argv[1]}")
print(token)
' "$resp"
}

post_json() {
  local path="$1"
  local token="$2"
  local body="$3"
  local expected_code="$4"
  local raw code resp
  raw=$(curl -s -S -w '\n%{http_code}' -X POST "$BASE_URL$path" \
    -H "Authorization: Bearer $token" \
    -H "Content-Type: application/json" \
    -d "$body")
  code="${raw##*$'\n'}"
  resp="${raw%$'\n'*}"
  if [ "$code" != "$expected_code" ]; then
    fail "POST $path expected $expected_code, got $code | $resp"
  fi
  printf '%s' "$resp"
}

TMP_DIR=$(mktemp -d)
trap 'rm -rf "$TMP_DIR"' EXIT

# Tạo mẫu ảnh PNG, audio WAV, video MP4 hợp lệ (đúng magic bytes)
python3 - "$TMP_DIR" <<'PY'
import pathlib, sys
d = pathlib.Path(sys.argv[1])
(d / "diagram.png").write_bytes(b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x02\x00\x00\x00\x90wS\xde")
(d / "track1.wav").write_bytes(b"RIFF\x24\x00\x00\x00WAVEfmt \x10\x00\x00\x00\x01\x00\x01\x00\x44\xac\x00\x00\x88\x58\x01\x00\x02\x00\x10\x00data\x00\x00\x00\x00")
(d / "experiment.mp4").write_bytes(b"\x00\x00\x00\x18ftypisom\x00\x00\x02\x00isomiso2mp41")
PY

echo "=== 0. Waiting for server at $BASE_URL ==="
wait_for_server
log_pass "Server is ready at $BASE_URL"

TEACHER_TOKEN=$(login_token "teacher" "teacher")
STUDENT_TOKEN=$(login_token "student" "student")
log_pass "Logged in teacher & student"

echo "=== 1. Upload Media Files (Image PNG, Audio WAV, Video MP4) ==="
upload_media() {
  local filepath="$1"
  local mime="$2"
  local category="$3"
  local raw code body
  raw=$(curl -s -S -w '\n%{http_code}' -X POST "$BASE_URL/api/v1/files/upload?category=$category&visibility=PUBLIC" \
    -H "Authorization: Bearer $TEACHER_TOKEN" \
    -F "file=@$filepath;type=$mime")
  code="${raw##*$'\n'}"
  body="${raw%$'\n'*}"
  [ "$code" = "201" ] || fail "Upload $category expected 201, got $code | $body"
  python3 -c 'import json, sys; print(json.loads(sys.argv[1])["data"]["id"])' "$body"
}

IMG_ID=$(upload_media "$TMP_DIR/diagram.png" "image/png" "MEDIA_IMAGE")
AUDIO_ID=$(upload_media "$TMP_DIR/track1.wav" "audio/wav" "MEDIA_AUDIO")
VIDEO_ID=$(upload_media "$TMP_DIR/experiment.mp4" "video/mp4" "MEDIA_VIDEO")
log_pass "Uploaded PNG ($IMG_ID), WAV ($AUDIO_ID), MP4 ($VIDEO_ID) to MinIO"

echo "=== 2. Create All 7 Question Types (with Image/Audio/Video + Sequential numericId) ==="
extract_id_and_num() {
  python3 -c 'import json, sys; d = json.loads(sys.argv[1])["data"]; print(d["id"], d["numericId"])' "$1"
}

# 1. SINGLE_CHOICE (with image)
Q1_RESP=$(post_json "/api/v1/questions" "$TEACHER_TOKEN" "{
  \"type\": \"SINGLE_CHOICE\",
  \"content\": [
    {\"type\": \"text\", \"text\": \"Quan sát hình và chọn đáp án đúng cho \$x^2-3x+2=0\$:\"},
    {\"type\": \"image\", \"fileId\": \"$IMG_ID\", \"caption\": \"Hình 1\", \"kind\": \"graph\"}
  ],
  \"payload\": {
    \"type\": \"SINGLE_CHOICE\",
    \"options\": [
      {\"key\": \"A\", \"content\": [{\"type\": \"text\", \"text\": \"\$\\\\{1;2\\\\}\$\"}]},
      {\"key\": \"B\", \"content\": [{\"type\": \"text\", \"text\": \"\$\\\\{-1;2\\\\}\$\"}]}
    ],
    \"shuffleOptions\": true
  },
  \"answer\": {\"type\": \"SINGLE_CHOICE\", \"key\": \"A\"},
  \"solution\": [{\"type\": \"text\", \"text\": \"Phân tích nhân tử (x-1)(x-2)=0.\"}],
  \"defaultPoints\": 0.25,
  \"subject\": \"Toán\",
  \"grade\": \"12\",
  \"difficulty\": \"RECOGNITION\",
  \"tags\": [\"phuong-trinh\", \"dai-so\"]
}" 201)
read -r Q1_ID Q1_NUM <<< "$(extract_id_and_num "$Q1_RESP")"

# 2. MULTIPLE_CHOICE
Q2_RESP=$(post_json "/api/v1/questions" "$TEACHER_TOKEN" '{
  "type": "MULTIPLE_CHOICE",
  "content": [{"type": "text", "text": "Chọn các số nguyên tố:"}],
  "payload": {
    "type": "MULTIPLE_CHOICE",
    "options": [
      {"key": "A", "content": [{"type": "text", "text": "2"}]},
      {"key": "B", "content": [{"type": "text", "text": "3"}]},
      {"key": "C", "content": [{"type": "text", "text": "4"}]}
    ]
  },
  "answer": {"type": "MULTIPLE_CHOICE", "keys": ["A", "B"]},
  "defaultPoints": 0.5,
  "subject": "Toán"
}' 201)
read -r Q2_ID Q2_NUM <<< "$(extract_id_and_num "$Q2_RESP")"

# 3. SHORT_ANSWER
Q3_RESP=$(post_json "/api/v1/questions" "$TEACHER_TOKEN" '{
  "type": "SHORT_ANSWER",
  "content": [{"type": "text", "text": "Tính tích phân từ 0 đến 1 của x dx:"}],
  "answer": {"type": "SHORT_ANSWER", "value": "0.5", "acceptable": ["1/2", "0,5"]},
  "defaultPoints": 0.5,
  "subject": "Toán"
}' 201)
read -r Q3_ID Q3_NUM <<< "$(extract_id_and_num "$Q3_RESP")"

# 4. ESSAY (with video)
Q4_RESP=$(post_json "/api/v1/questions" "$TEACHER_TOKEN" "{
  \"type\": \"ESSAY\",
  \"content\": [
    {\"type\": \"text\", \"text\": \"Xem video thí nghiệm và giải thích hiện tượng:\"},
    {\"type\": \"video\", \"fileId\": \"$VIDEO_ID\", \"label\": \"Video thí nghiệm 1\", \"durationSeconds\": 60}
  ],
  \"payload\": {
    \"type\": \"ESSAY\",
    \"parts\": [{\"label\": \"a\", \"content\": [{\"type\": \"text\", \"text\": \"Nêu hiện tượng quan sát được.\"}], \"points\": 1.0}],
    \"rubric\": [{\"criterion\": [{\"type\": \"text\", \"text\": \"Viết đúng phương trình phản ứng\"}], \"points\": 1.0}]
  },
  \"answer\": {\"type\": \"ESSAY\", \"content\": [{\"type\": \"text\", \"text\": \"Kết tủa trắng xuất hiện.\"}]},
  \"defaultPoints\": 2.0,
  \"subject\": \"Hóa học\"
}" 201)
read -r Q4_ID Q4_NUM <<< "$(extract_id_and_num "$Q4_RESP")"

# 5. TRUE_FALSE (single statement)
Q5_RESP=$(post_json "/api/v1/questions" "$TEACHER_TOKEN" '{
  "type": "TRUE_FALSE",
  "content": [{"type": "text", "text": "Số 2 là số nguyên tố chẵn duy nhất."}],
  "answer": {"type": "TRUE_FALSE", "value": true},
  "defaultPoints": 0.25
}' 201)
read -r Q5_ID Q5_NUM <<< "$(extract_id_and_num "$Q5_RESP")"

# 6. TRUE_FALSE_MULTI (4 statements a, b, c, d)
Q6_RESP=$(post_json "/api/v1/questions" "$TEACHER_TOKEN" '{
  "type": "TRUE_FALSE_MULTI",
  "content": [{"type": "text", "text": "Cho hàm số $f(x) = x^3 - 3x$."}],
  "payload": {
    "type": "TRUE_FALSE_MULTI",
    "statements": [
      {"key": "a", "content": [{"type": "text", "text": "$f\u0027(x) = 3x^2 - 3$"}]},
      {"key": "b", "content": [{"type": "text", "text": "Hàm số đạt cực đại tại $x=1$"}]},
      {"key": "c", "content": [{"type": "text", "text": "$f(0) = 0$"}]},
      {"key": "d", "content": [{"type": "text", "text": "Hàm số đồng biến trên $\\mathbb{R}$"}]}
    ]
  },
  "answer": {"type": "TRUE_FALSE_MULTI", "values": {"a": true, "b": false, "c": true, "d": false}},
  "defaultPoints": 1.0
}' 201)
read -r Q6_ID Q6_NUM <<< "$(extract_id_and_num "$Q6_RESP")"

# 7. DRAG_AND_DROP (3 blanks, 5 choices >= 3 blanks)
Q7_RESP=$(post_json "/api/v1/questions" "$TEACHER_TOKEN" '{
  "type": "DRAG_AND_DROP",
  "content": [{"type": "text", "text": "Nước sôi ở [[blank:1]], đóng băng ở [[blank:2]] và công thức hóa học là [[blank:3]]."}],
  "payload": {
    "type": "DRAG_AND_DROP",
    "blanks": [
      {"key": "1", "label": "Nhiệt độ sôi"},
      {"key": "2", "label": "Nhiệt độ đóng băng"},
      {"key": "3", "label": "Công thức"}
    ],
    "choices": [
      {"key": "c1", "content": [{"type": "text", "text": "$100^\\circ\\mathrm{C}$"}]},
      {"key": "c2", "content": [{"type": "text", "text": "$0^\\circ\\mathrm{C}$"}]},
      {"key": "c3", "content": [{"type": "text", "text": "$\\mathrm{H_2O}$"}]},
      {"key": "c4", "content": [{"type": "text", "text": "$50^\\circ\\mathrm{C}$"}]},
      {"key": "c5", "content": [{"type": "text", "text": "$\\mathrm{CO_2}$"}]}
    ],
    "allowReuseChoice": false
  },
  "answer": {"type": "DRAG_AND_DROP", "mappings": {"1": "c1", "2": "c2", "3": "c3"}},
  "defaultPoints": 1.5
}' 201)
read -r Q7_ID Q7_NUM <<< "$(extract_id_and_num "$Q7_RESP")"

[ "$Q7_NUM" -gt "$Q1_NUM" ] || fail "Expected sequential numericId growth"
log_pass "Created all 7 question types (numericIds: $Q1_NUM..$Q7_NUM)"

# Lookup by numericId + verify media resolvedUrl
BY_NUM_RESP=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" \
  "$BASE_URL/api/v1/questions/by-number/$Q1_NUM")
python3 -c '
import json, sys
d = json.loads(sys.argv[1])["data"]
assert d["numericId"] == int(sys.argv[2]), d
img = d["content"][1]
assert img["type"] == "image" and img["resolvedUrl"].startswith("http"), img
' "$BY_NUM_RESP" "$Q1_NUM"
log_pass "Lookup question by numericId ($Q1_NUM) + resolved MinIO image URL verified"

# Invalid DRAG_AND_DROP (choices < blanks -> 400)
post_json "/api/v1/questions" "$TEACHER_TOKEN" '{
  "type": "DRAG_AND_DROP",
  "content": [{"type": "text", "text": "Điền [[blank:1]] và [[blank:2]]."}],
  "payload": {
    "type": "DRAG_AND_DROP",
    "blanks": [{"key": "1"}, {"key": "2"}],
    "choices": [{"key": "c1", "content": [{"type": "text", "text": "Only one"}]}]
  }
}' 400 > /dev/null
log_pass "Rejected DRAG_AND_DROP with fewer choices than blanks (HTTP 400)"

echo "=== 3. Create Question Group (Audio + Image + 1 Existing Bank Question + 1 Inline New Question) ==="
GRP_RESP=$(post_json "/api/v1/question-groups" "$TEACHER_TOKEN" "{
  \"label\": \"Questions 1-2\",
  \"title\": \"Listening Passage 1\",
  \"introduction\": [
    {\"type\": \"text\", \"text\": \"Nghe đoạn audio và quan sát hình để trả lời câu hỏi:\"},
    {\"type\": \"audio\", \"fileId\": \"$AUDIO_ID\", \"label\": \"Track 1\", \"durationSeconds\": 30},
    {\"type\": \"image\", \"fileId\": \"$IMG_ID\", \"caption\": \"Sơ đồ\"}
  ],
  \"subject\": \"Tiếng Anh\",
  \"grade\": \"12\",
  \"questions\": [
    {\"questionId\": \"$Q2_ID\", \"pointsOverride\": 0.5},
    {
      \"newQuestion\": {
        \"type\": \"SHORT_ANSWER\",
        \"content\": [{\"type\": \"text\", \"text\": \"Người nói nhắc đến thành phố nào?\"}],
        \"answer\": {\"type\": \"SHORT_ANSWER\", \"value\": \"Hanoi\"},
        \"defaultPoints\": 0.5
      }
    }
  ]
}" 201)
read -r GRP_ID GRP_NUM <<< "$(extract_id_and_num "$GRP_RESP")"
INLINE_GRP_Q_ID=$(python3 -c 'import json, sys; print(json.loads(sys.argv[1])["data"]["questions"][1]["question"]["id"])' "$GRP_RESP")
log_pass "Created QuestionGroup #$GRP_NUM (1 existing + 1 inline new question)"

curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" \
  "$BASE_URL/api/v1/question-groups/by-number/$GRP_NUM" | python3 -c '
import json, sys
d = json.load(sys.stdin)["data"]
assert len(d["questions"]) == 2
assert d["introduction"][1]["resolvedUrl"].startswith("http")
'
log_pass "Lookup QuestionGroup by numericId ($GRP_NUM) + audio/image URLs verified"

echo "=== 4. Create Multi-Section Exam (Dual-Mode: Existing Bank + Inline New + QuestionGroup + Section Video) ==="
EXAM_RESP=$(post_json "/api/v1/exams" "$TEACHER_TOKEN" "{
  \"title\": \"ĐỀ THI TỔNG HỢP 2026\",
  \"subject\": \"Tổng hợp\",
  \"grade\": \"12\",
  \"examType\": \"Thi thử\",
  \"examCode\": \"2026-A\",
  \"schoolYear\": \"2025-2026\",
  \"durationMinutes\": 90,
  \"instructions\": [{\"type\": \"text\", \"text\": \"Thí sinh đọc kỹ đề trước khi làm.\"}],
  \"closing\": [{\"type\": \"text\", \"text\": \"--- HẾT ---\"}],
  \"sections\": [
    {
      \"label\": \"PHẦN I\",
      \"title\": \"Trắc nghiệm & Nghe hiểu\",
      \"introduction\": [
        {\"type\": \"text\", \"text\": \"Xem video hướng dẫn phần I:\"},
        {\"type\": \"video\", \"fileId\": \"$VIDEO_ID\", \"label\": \"Intro video\"}
      ],
      \"items\": [
        {\"mode\": \"EXISTING_QUESTION\", \"questionId\": \"$Q1_ID\", \"displayNumber\": \"1\"},
        {\"mode\": \"EXISTING_QUESTION_GROUP\", \"questionGroupId\": \"$GRP_ID\", \"displayLabel\": \"Câu 2-3\"},
        {
          \"mode\": \"NEW_QUESTION\",
          \"displayNumber\": \"4\",
          \"newQuestion\": {
            \"type\": \"TRUE_FALSE\",
            \"content\": [{\"type\": \"text\", \"text\": \"Câu nhập tay trực tiếp khi tạo đề.\"}],
            \"answer\": {\"type\": \"TRUE_FALSE\", \"value\": false},
            \"defaultPoints\": 0.25
          }
        }
      ]
    },
    {
      \"label\": \"PHẦN II\",
      \"title\": \"Đúng sai nhiều ý, Kéo thả & Tự luận\",
      \"items\": [
        {\"mode\": \"EXISTING_QUESTION\", \"questionId\": \"$Q6_ID\", \"displayNumber\": \"5\"},
        {\"mode\": \"EXISTING_QUESTION\", \"questionId\": \"$Q7_ID\", \"displayNumber\": \"6\"},
        {\"mode\": \"EXISTING_QUESTION\", \"questionId\": \"$Q4_ID\", \"displayNumber\": \"7\"}
      ]
    }
  ]
}" 201)
read -r EXAM_ID EXAM_NUM <<< "$(extract_id_and_num "$EXAM_RESP")"
INLINE_EXAM_Q_ID=$(python3 -c 'import json, sys; print(json.loads(sys.argv[1])["data"]["sections"][0]["items"][2]["question"]["id"])' "$EXAM_RESP")

python3 -c '
import json, sys
d = json.loads(sys.argv[1])["data"]
assert d["totalQuestions"] == 7, d["totalQuestions"]
assert len(d["sections"]) == 2
assert d["hasAnswers"] is True
assert d["sections"][0]["introduction"][1]["resolvedUrl"].startswith("http")
' "$EXAM_RESP"
log_pass "Created multi-section Exam #$EXAM_NUM (totalQuestions=7, dual-mode + section video verified)"

# Verify Presigned media URL inside exam actually downloads from MinIO!
VIDEO_PRESIGNED_URL=$(python3 -c 'import json, sys; print(json.loads(sys.argv[1])["data"]["sections"][0]["introduction"][1]["resolvedUrl"])' "$EXAM_RESP")
curl -s -S -f -o /dev/null "$VIDEO_PRESIGNED_URL"
log_pass "Verified resolved video Presigned URL downloads cleanly from MinIO"

# Lookup exam by numericId & full endpoint
curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/exams/by-number/$EXAM_NUM" > /dev/null
curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/exams/$EXAM_ID/full" > /dev/null
log_pass "Lookup Exam by numericId ($EXAM_NUM) and /full succeeded"

echo "=== 5. Publish Exam & Verify No-FK Integrity Guard (409 on deleting used Question/Group) ==="
PUB_CODE=$(curl -s -o /dev/null -w '%{http_code}' -X PATCH "$BASE_URL/api/v1/exams/$EXAM_ID/status" \
  -H "Authorization: Bearer $TEACHER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"status":"PUBLISHED"}')
[ "$PUB_CODE" = "200" ] || fail "Publish exam expected 200, got $PUB_CODE"

DEL_USED_Q=$(curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/questions/$Q1_ID" \
  -H "Authorization: Bearer $TEACHER_TOKEN")
[ "$DEL_USED_Q" = "409" ] || fail "Deleting question in PUBLISHED exam expected 409, got $DEL_USED_Q"

DEL_USED_GRP_Q=$(curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/questions/$Q2_ID" \
  -H "Authorization: Bearer $TEACHER_TOKEN")
[ "$DEL_USED_GRP_Q" = "409" ] || fail "Deleting question inside group of PUBLISHED exam expected 409, got $DEL_USED_GRP_Q"

DEL_USED_GRP=$(curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/question-groups/$GRP_ID" \
  -H "Authorization: Bearer $TEACHER_TOKEN")
[ "$DEL_USED_GRP" = "409" ] || fail "Deleting group in PUBLISHED exam expected 409, got $DEL_USED_GRP"
log_pass "No-FK integrity guard blocked deleting questions & groups in PUBLISHED exam (HTTP 409)"

echo "=== 6. Cleanup Test Data ==="
curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/exams/$EXAM_ID" \
  -H "Authorization: Bearer $TEACHER_TOKEN" | grep -q '^200$' || fail "Delete exam failed"

curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/question-groups/$GRP_ID" \
  -H "Authorization: Bearer $TEACHER_TOKEN" | grep -q '^200$' || fail "Delete group failed"

for QID in "$Q1_ID" "$Q2_ID" "$Q3_ID" "$Q4_ID" "$Q5_ID" "$Q6_ID" "$Q7_ID" "$INLINE_GRP_Q_ID" "$INLINE_EXAM_Q_ID"; do
  curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/questions/$QID" \
    -H "Authorization: Bearer $TEACHER_TOKEN" | grep -q '^200$' || fail "Delete question $QID failed"
done

for FID in "$IMG_ID" "$AUDIO_ID" "$VIDEO_ID"; do
  curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/files/$FID" \
    -H "Authorization: Bearer $TEACHER_TOKEN" | grep -q '^200$' || fail "Delete media $FID failed"
done
log_pass "Cleaned up all test exams, groups, questions, and media files"

echo ""
echo "ALL $PASS_COUNT EXAM & QUESTION API CHECKS PASSED!"
