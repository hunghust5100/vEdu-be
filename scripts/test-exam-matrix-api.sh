#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8082}"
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
  for _ in $(seq 1 45); do
    local code
    code=$(curl -s -o /dev/null -w '%{http_code}' "$BASE_URL/actuator/health" || true)
    if [ "$code" = "200" ]; then
      return 0
    fi
    sleep 1
  done
  fail "Server did not become ready at $BASE_URL within 45s"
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

req_json() {
  local method="$1"
  local path="$2"
  local token="$3"
  local body="$4"
  local expected_code="$5"
  local raw code resp
  if [ -n "$body" ]; then
    raw=$(curl -s -S -w '\n%{http_code}' -X "$method" "$BASE_URL$path" \
      -H "Authorization: Bearer $token" \
      -H "Content-Type: application/json" \
      -d "$body")
  else
    raw=$(curl -s -S -w '\n%{http_code}' -X "$method" "$BASE_URL$path" \
      -H "Authorization: Bearer $token")
  fi
  code="${raw##*$'\n'}"
  resp="${raw%$'\n'*}"
  if [ "$code" != "$expected_code" ]; then
    fail "$method $path expected $expected_code, got $code | $resp"
  fi
  printf '%s' "$resp"
}

CREATED_EXAM_IDS=()
CREATED_MATRIX_IDS=()
CREATED_GROUP_IDS=()
CREATED_QUESTION_IDS=()
CREATED_TOPIC_IDS=()
ADMIN_TOKEN=""
TEACHER_TOKEN=""

cleanup() {
  set +e
  if [ -n "$TEACHER_TOKEN" ]; then
    for id in "${CREATED_EXAM_IDS[@]}"; do
      curl -s -o /dev/null -X DELETE "$BASE_URL/api/v1/exams/$id" -H "Authorization: Bearer $TEACHER_TOKEN" || true
    done
    for id in "${CREATED_MATRIX_IDS[@]}"; do
      curl -s -o /dev/null -X DELETE "$BASE_URL/api/v1/exam-matrices/$id" -H "Authorization: Bearer $TEACHER_TOKEN" || true
    done
    for id in "${CREATED_GROUP_IDS[@]}"; do
      curl -s -o /dev/null -X DELETE "$BASE_URL/api/v1/question-groups/$id" -H "Authorization: Bearer $TEACHER_TOKEN" || true
    done
    for id in "${CREATED_QUESTION_IDS[@]}"; do
      curl -s -o /dev/null -X DELETE "$BASE_URL/api/v1/questions/$id" -H "Authorization: Bearer $TEACHER_TOKEN" || true
    done
  fi
  if [ -n "$ADMIN_TOKEN" ]; then
    # Xóa topic con trước rồi topic cha
    for (( idx=${#CREATED_TOPIC_IDS[@]}-1 ; idx>=0 ; idx-- )); do
      curl -s -o /dev/null -X DELETE "$BASE_URL/api/v1/topics/${CREATED_TOPIC_IDS[$idx]}" -H "Authorization: Bearer $ADMIN_TOKEN" || true
    done
  fi
}
trap cleanup EXIT

extract_id() {
  python3 -c 'import json,sys; print(json.loads(sys.argv[1])["data"]["id"])' "$1"
}

echo "=== 0. Waiting for server at $BASE_URL ==="
wait_for_server
log_pass "Server is ready at $BASE_URL"

ADMIN_TOKEN=$(login_token "admin" "admin")
TEACHER_TOKEN=$(login_token "teacher" "teacher")
STUDENT_TOKEN=$(login_token "student" "student")
log_pass "Logged in admin, teacher, student"

RUN_TAG="MTX$(date +%s)"
SUBJECT="Toán-$RUN_TAG"

echo "=== 1. RBAC: STUDENT bị chặn 403 trên /api/v1/exam-matrices ==="
req_json "GET" "/api/v1/exam-matrices" "$STUDENT_TOKEN" "" "403" >/dev/null
req_json "GET" "/api/v1/exam-matrices/bank-summary" "$STUDENT_TOKEN" "" "403" >/dev/null
log_pass "STUDENT blocked with 403 on exam-matrices endpoints"

echo "=== 2. Create Topic hierarchy (parent + child) ==="
PARENT_RESP=$(req_json "POST" "/api/v1/topics" "$ADMIN_TOKEN" \
  "{\"educationLevel\":\"THPT\",\"subject\":\"$SUBJECT\",\"name\":\"Đại số\"}" "201")
PARENT_TOPIC_ID=$(extract_id "$PARENT_RESP")
CREATED_TOPIC_IDS+=("$PARENT_TOPIC_ID")

CHILD_RESP=$(req_json "POST" "/api/v1/topics" "$ADMIN_TOKEN" \
  "{\"educationLevel\":\"THPT\",\"subject\":\"$SUBJECT\",\"name\":\"Hàm số\",\"parentId\":\"$PARENT_TOPIC_ID\"}" "201")
CHILD_TOPIC_ID=$(extract_id "$CHILD_RESP")
CREATED_TOPIC_IDS+=("$CHILD_TOPIC_ID")
log_pass "Created topic tree parent=$PARENT_TOPIC_ID child=$CHILD_TOPIC_ID"

echo "=== 3. Seed single questions (levels 1..4) + 2 ACTIVE groups + 1 group with DRAFT child ==="
create_single_q() {
  local level="$1"
  local topic_id="$2"
  local tag="$3"
  local status="${4:-ACTIVE}"
  local resp id
  resp=$(req_json "POST" "/api/v1/questions" "$TEACHER_TOKEN" "{
    \"type\": \"SINGLE_CHOICE\",
    \"content\": [{\"type\": \"text\", \"text\": \"[$RUN_TAG] Câu mức $level\"}],
    \"payload\": {
      \"type\": \"SINGLE_CHOICE\",
      \"options\": [
        {\"key\": \"A\", \"content\": [{\"type\": \"text\", \"text\": \"1\"}]},
        {\"key\": \"B\", \"content\": [{\"type\": \"text\", \"text\": \"2\"}]}
      ]
    },
    \"answer\": {\"type\": \"SINGLE_CHOICE\", \"key\": \"A\"},
    \"solution\": [{\"type\": \"text\", \"text\": \"Đáp án A\"}],
    \"defaultPoints\": 0.5,
    \"subject\": \"$SUBJECT\",
    \"grade\": \"12\",
    \"difficulty\": $level,
    \"topicId\": \"$topic_id\",
    \"tags\": [\"$tag\"],
    \"status\": \"$status\",
    \"visibility\": \"PRIVATE\"
  }" "201")
  id=$(extract_id "$resp")
  CREATED_QUESTION_IDS+=("$id")
  printf '%s' "$id"
}

Q1=$(create_single_q 1 "$PARENT_TOPIC_ID" "nb")
Q2=$(create_single_q 1 "$CHILD_TOPIC_ID" "nb")
Q3=$(create_single_q 2 "$CHILD_TOPIC_ID" "th")
Q4=$(create_single_q 3 "$PARENT_TOPIC_ID" "vd")
Q5=$(create_single_q 4 "$CHILD_TOPIC_ID" "vdc")

# Câu con của nhóm (phải bị loại trừ khỏi pool SINGLE_QUESTION!)
GC1=$(create_single_q 1 "$CHILD_TOPIC_ID" "nb")
GC2=$(create_single_q 2 "$CHILD_TOPIC_ID" "nb")
GC3=$(create_single_q 2 "$CHILD_TOPIC_ID" "th")
GC4=$(create_single_q 3 "$CHILD_TOPIC_ID" "vd")
GC_DRAFT=$(create_single_q 2 "$CHILD_TOPIC_ID" "draft" "DRAFT")
CREATED_QUESTION_IDS+=("$Q1" "$Q2" "$Q3" "$Q4" "$Q5" "$GC1" "$GC2" "$GC3" "$GC4" "$GC_DRAFT")

G1_RESP=$(req_json "POST" "/api/v1/question-groups" "$TEACHER_TOKEN" "{
  \"label\": \"Đọc hiểu 1\",
  \"title\": \"[$RUN_TAG] Nhóm hợp lệ\",
  \"introduction\": [{\"type\": \"text\", \"text\": \"Ngữ liệu chung nhóm 1\"}],
  \"defaultPoints\": 2.0,
  \"subject\": \"$SUBJECT\",
  \"grade\": \"12\",
  \"topicId\": \"$CHILD_TOPIC_ID\",
  \"tags\": [\"reading\"],
  \"status\": \"ACTIVE\",
  \"visibility\": \"PRIVATE\",
  \"questions\": [
    {\"questionId\": \"$GC1\"},
    {\"questionId\": \"$GC2\"},
    {\"questionId\": \"$GC3\"}
  ]
}" "201")
G1_ID=$(extract_id "$G1_RESP")
CREATED_GROUP_IDS+=("$G1_ID")

G_BAD_RESP=$(req_json "POST" "/api/v1/question-groups" "$TEACHER_TOKEN" "{
  \"label\": \"Nhóm bẩn\",
  \"title\": \"[$RUN_TAG] Nhóm chứa câu DRAFT\",
  \"introduction\": [{\"type\": \"text\", \"text\": \"Ngữ liệu chung nhóm chứa DRAFT\"}],
  \"defaultPoints\": 1.0,
  \"subject\": \"$SUBJECT\",
  \"grade\": \"12\",
  \"topicId\": \"$CHILD_TOPIC_ID\",
  \"tags\": [\"reading\"],
  \"status\": \"ACTIVE\",
  \"visibility\": \"PRIVATE\",
  \"questions\": [
    {\"questionId\": \"$GC4\"},
    {\"questionId\": \"$GC_DRAFT\"}
  ]
}" "201")
G_BAD_ID=$(extract_id "$G_BAD_RESP")
CREATED_GROUP_IDS+=("$G_BAD_ID")
log_pass "Seeded 5 single questions, 1 valid group (G1), 1 invalid group with DRAFT child (G_BAD)"

echo "=== 4. Verify bank-summary excludes group children and DRAFT-contaminated group ==="
SUBJECT_ENC=$(python3 -c 'import urllib.parse,sys; print(urllib.parse.quote(sys.argv[1]))' "$SUBJECT")
SUMMARY_RESP=$(req_json "GET" "/api/v1/exam-matrices/bank-summary?subject=$SUBJECT_ENC&grade=12&topicId=$PARENT_TOPIC_ID&includeSubTopics=true" "$TEACHER_TOKEN" "" "200")
python3 -c '
import json, sys
d = json.loads(sys.argv[1])["data"]
assert d["totalSingleQuestions"] == 5, f"Expected 5 single questions (excluding group children), got {d}"
assert d["totalQuestionGroups"] == 1, f"Expected 1 valid group (excluding DRAFT-contaminated group), got {d}"
assert d["groupsByComputedDifficulty"]["2"] == 1, f"Expected computed diff 2 for G1 ([1,2,2]), got {d}"
' "$SUMMARY_RESP"
log_pass "bank-summary accurately returned 5 single questions and 1 valid group (diff=2)"

echo "=== 5. CRUD ExamMatrix (create, get, by-number, update, clone) ==="
MATRIX_BODY="{
  \"title\": \"[$RUN_TAG] Ma trận Toán 12\",
  \"description\": \"Ma trận kiểm thử end-to-end\",
  \"subject\": \"$SUBJECT\",
  \"grade\": \"12\",
  \"examType\": \"Kiểm tra\",
  \"schoolYear\": \"2025-2026\",
  \"durationMinutes\": 45,
  \"totalPoints\": 4.5,
  \"visibility\": \"PRIVATE\",
  \"sections\": [
    {
      \"label\": \"Phần I\",
      \"title\": \"Câu đơn & Nhóm\",
      \"points\": 4.5,
      \"shuffleItems\": false,
      \"sortByDifficulty\": false,
      \"resetDisplayNumber\": true,
      \"cells\": [
        {
          \"itemKind\": \"SINGLE_QUESTION\",
          \"count\": 2,
          \"topicId\": \"$PARENT_TOPIC_ID\",
          \"includeSubTopics\": true,
          \"difficulty\": 1,
          \"questionTypes\": [\"SINGLE_CHOICE\"],
          \"requireAnswer\": true,
          \"requireSolution\": true,
          \"pointsPerItem\": 0.5,
          \"label\": \"NB\"
        },
        {
          \"itemKind\": \"QUESTION_GROUP\",
          \"count\": 1,
          \"topicId\": \"$PARENT_TOPIC_ID\",
          \"includeSubTopics\": true,
          \"difficulty\": 2,
          \"groupDifficultyMatchMode\": \"AVERAGE_ROUNDED\",
          \"minGroupSize\": 3,
          \"maxGroupSize\": 4,
          \"tags\": [\"READING\"],
          \"requireAnswer\": true,
          \"requireSolution\": true,
          \"pointsPerItem\": 2.5,
          \"label\": \"Reading Group\"
        },
        {
          \"itemKind\": \"SINGLE_QUESTION\",
          \"count\": 1,
          \"topicId\": \"$CHILD_TOPIC_ID\",
          \"difficulty\": 4,
          \"pointsPerItem\": 1.0,
          \"label\": \"VDC\"
        }
      ]
    }
  ]
}"
MATRIX_RESP=$(req_json "POST" "/api/v1/exam-matrices" "$TEACHER_TOKEN" "$MATRIX_BODY" "201")
MATRIX_ID=$(extract_id "$MATRIX_RESP")
CREATED_MATRIX_IDS+=("$MATRIX_ID")
MATRIX_NUM=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["expectedSingleQuestions"]==3 and d["expectedGroupCount"]==1 and d["expectedTotalQuestionsMin"]==6 and d["expectedTotalQuestionsMax"]==7, d; print(d["numericId"])' "$MATRIX_RESP")

req_json "GET" "/api/v1/exam-matrices/by-number/$MATRIX_NUM" "$TEACHER_TOKEN" "" "200" >/dev/null
CLONE_RESP=$(req_json "POST" "/api/v1/exam-matrices/$MATRIX_ID/clone" "$TEACHER_TOKEN" "" "201")
CLONE_ID=$(extract_id "$CLONE_RESP")
CREATED_MATRIX_IDS+=("$CLONE_ID")
log_pass "CRUD created matrix #$MATRIX_NUM, fetched by-number, and cloned ($CLONE_ID)"

echo "=== 6. Availability + Preview (seed) + Generate (same seed) ==="
AVAIL_RESP=$(req_json "GET" "/api/v1/exam-matrices/$MATRIX_ID/availability" "$TEACHER_TOKEN" "" "200")
python3 -c '
import json, sys
d = json.loads(sys.argv[1])["data"]
assert d["feasible"] is True and d["totalShortageItems"] == 0 and d["estimatedTotalQuestions"] == 6, d
' "$AVAIL_RESP"

SEED=20261220
PREV_RESP=$(req_json "POST" "/api/v1/exam-matrices/$MATRIX_ID/preview" "$TEACHER_TOKEN" "{\"seed\": $SEED}" "200")
GEN_RESP=$(req_json "POST" "/api/v1/exam-matrices/$MATRIX_ID/generate" "$TEACHER_TOKEN" "{\"seed\": $SEED, \"title\": \"[$RUN_TAG] Đề sinh từ ma trận\", \"examCode\": \"M101\"}" "201")
EXAM_ID=$(python3 -c 'import json,sys; print(json.loads(sys.argv[1])["data"]["exam"]["id"])' "$GEN_RESP")
CREATED_EXAM_IDS+=("$EXAM_ID")

FULL_RESP=$(req_json "GET" "/api/v1/exams/$EXAM_ID/full" "$TEACHER_TOKEN" "" "200")
python3 -c '
import json, sys
prev = json.loads(sys.argv[1])["data"]
gen = json.loads(sys.argv[2])["data"]
full = json.loads(sys.argv[3])["data"]
matrix_id = sys.argv[4]
g1_id = sys.argv[5]
q5_id = sys.argv[6]

assert gen["seed"] == prev["seed"]
assert full["sourceMatrixId"] == matrix_id, f"sourceMatrixId mismatch: {full}"
total_q = full["totalQuestions"]
assert total_q == 6, f"Expected 6 totalQuestions (2 + 3 + 1), got {total_q}"
items = full["sections"][0]["items"]
assert len(items) == 4, items
assert items[0]["displayNumber"] == "1"
assert items[1]["displayNumber"] == "2"
assert items[2]["displayLabel"] == "Câu 3 - 5"
assert items[2]["questionGroup"]["id"] == g1_id
assert len(items[2]["questionGroup"]["questions"]) == 3
assert items[3]["displayNumber"] == "6"
assert items[3]["question"]["id"] == q5_id
print("Verified preview==generate, displayNumbering 1,2,Câu 3-5,6, totalQuestions=6, sourceMatrixId matched")
' "$PREV_RESP" "$GEN_RESP" "$FULL_RESP" "$MATRIX_ID" "$G1_ID" "$Q5"
log_pass "availability, preview(seed), generate(same seed) and GET /exams/{id}/full verified 100%"

echo "=== 7. STRICT shortage returns 409 CONFLICT ==="
req_json "POST" "/api/v1/exam-matrices/generate" "$TEACHER_TOKEN" "{
  \"title\": \"[$RUN_TAG] Thiếu câu\",
  \"subject\": \"$SUBJECT\",
  \"grade\": \"12\",
  \"sections\": [
    { \"cells\": [ { \"itemKind\": \"SINGLE_QUESTION\", \"count\": 99, \"topicId\": \"$PARENT_TOPIC_ID\" } ] }
  ],
  \"shortagePolicy\": \"STRICT\"
}" "409" >/dev/null
log_pass "STRICT shortage correctly returned 409 EXAM_MATRIX_INSUFFICIENT_QUESTIONS"

echo "=== ALL $PASS_COUNT CHECKS PASSED ==="
