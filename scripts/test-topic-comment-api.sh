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
  curl -s -S -f -X POST "$BASE_URL/api/v1/auth/login" \
    -H "Content-Type: application/json" \
    -d "{\"identifier\":\"$username\",\"password\":\"$password\"}" \
    | python3 -c 'import json,sys; print(json.load(sys.stdin)["data"]["accessToken"])'
}

TMP_DIR=$(mktemp -d)
trap 'rm -rf "$TMP_DIR"' EXIT

python3 - "$TMP_DIR" <<'PY'
import pathlib, sys
d = pathlib.Path(sys.argv[1])
# 1x1 PNG hợp lệ đúng magic bytes
(d / "student-draft.png").write_bytes(
    b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x02\x00\x00\x00\x90wS\xde"
    b"\x00\x00\x00\x0cIDATx\x9cc\xf8\xcf\xc0\x00\x00\x03\x01\x01\x00\x18\xdd\x8d\xb0\x00\x00\x00\x00IEND\xaeB`\x82"
)
PY

echo "=== 0. Waiting for server at $BASE_URL ==="
wait_for_server
log_pass "Server is ready at $BASE_URL"

ADMIN_TOKEN=$(login_token "admin" "admin")
TEACHER_TOKEN=$(login_token "teacher" "teacher")
STUDENT_TOKEN=$(login_token "student" "student")
log_pass "Logged in admin, teacher, student"

RUN_TAG="E2E$(date +%s)"

echo "=== 1. Topic RBAC (only ADMIN creates/manages; TEACHER & STUDENT read) ==="
T_CODE=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE_URL/api/v1/topics" \
  -H "Authorization: Bearer $TEACHER_TOKEN" -H "Content-Type: application/json" \
  -d "{\"educationLevel\":\"THPT\",\"subject\":\"Toán $RUN_TAG\",\"name\":\"Hàm số\"}")
S_CODE=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$BASE_URL/api/v1/topics" \
  -H "Authorization: Bearer $STUDENT_TOKEN" -H "Content-Type: application/json" \
  -d "{\"educationLevel\":\"THPT\",\"subject\":\"Toán $RUN_TAG\",\"name\":\"Hàm số\"}")
[ "$T_CODE" = "403" ] || fail "Teacher POST /topics expected 403, got $T_CODE"
[ "$S_CODE" = "403" ] || fail "Student POST /topics expected 403, got $S_CODE"

PARENT_TOPIC_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/topics" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d "{\"educationLevel\":\"THPT\",\"subject\":\"Toán $RUN_TAG\",\"name\":\"Hàm số\"}")
PARENT_TOPIC_ID=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["fullPath"]=="THPT / Toán '"$RUN_TAG"' / Hàm số", d; print(d["id"])' "$PARENT_TOPIC_JSON")

CHILD_TOPIC_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/topics" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d "{\"educationLevel\":\"THPT\",\"subject\":\"Toán $RUN_TAG\",\"name\":\"Cực trị hàm số\",\"parentId\":\"$PARENT_TOPIC_ID\"}")
CHILD_TOPIC_ID=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["fullPath"]=="THPT / Toán '"$RUN_TAG"' / Hàm số / Cực trị hàm số" and d["depth"]==1, d; print(d["id"])' "$CHILD_TOPIC_JSON")

UNI_TOPIC_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/topics" \
  -H "Authorization: Bearer $ADMIN_TOKEN" -H "Content-Type: application/json" \
  -d "{\"educationLevel\":\"DAI_HOC\",\"subject\":\"Giải tích 1 $RUN_TAG\",\"name\":\"Tích phân suy rộng\"}")
UNI_TOPIC_ID=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["fullPath"]=="Đại học / Giải tích 1 '"$RUN_TAG"' / Tích phân suy rộng", d; print(d["id"])' "$UNI_TOPIC_JSON")

TREE_JSON=$(curl -s -S -f -H "Authorization: Bearer $STUDENT_TOKEN" "$BASE_URL/api/v1/topics/tree?educationLevel=THPT&subject=To%C3%A1n+$RUN_TAG")
python3 -c '
import json, sys
nodes = json.loads(sys.argv[1])["data"]
assert len(nodes) == 1 and len(nodes[0]["children"]) == 1, nodes
assert nodes[0]["children"][0]["name"] == "Cực trị hàm số"
' "$TREE_JSON"

SUBJ_JSON=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/topics/subjects?educationLevel=DAI_HOC")
python3 -c 'import json,sys; assert any("Giải tích 1 '"$RUN_TAG"'" in s for s in json.loads(sys.argv[1])["data"])' "$SUBJ_JSON"
log_pass "Verified ADMIN-only Topic creation, composite fullPath (THPT & Đại học), /tree and /subjects"

echo "=== 2. Question Difficulty Levels (1..4) + Single Topic Filtering ==="
Q1_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/questions" \
  -H "Authorization: Bearer $TEACHER_TOKEN" -H "Content-Type: application/json" \
  -d "{
    \"type\": \"TRUE_FALSE\",
    \"content\": [{\"type\":\"text\",\"text\":\"$RUN_TAG Câu mức 1 nhận biết.\"}],
    \"answer\": {\"type\":\"TRUE_FALSE\",\"value\":true},
    \"difficulty\": \"RECOGNITION\",
    \"topicId\": \"$PARENT_TOPIC_ID\",
    \"status\": \"ACTIVE\",
    \"visibility\": \"PRIVATE\"
  }")
Q1_ID=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["difficultyLevel"]==1 and d["topic"]["id"]=="'"$PARENT_TOPIC_ID"'" and d["subject"]=="Toán '"$RUN_TAG"'", d; print(d["id"])' "$Q1_JSON")

Q4_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/questions" \
  -H "Authorization: Bearer $TEACHER_TOKEN" -H "Content-Type: application/json" \
  -d "{
    \"type\": \"SHORT_ANSWER\",
    \"content\": [{\"type\":\"text\",\"text\":\"$RUN_TAG Câu mức 4 cực trị vận dụng cao.\"}],
    \"answer\": {\"type\":\"SHORT_ANSWER\",\"value\":\"3\",\"acceptable\":[\"3\"]},
    \"difficulty\": \"LEVEL_4\",
    \"topicId\": \"$CHILD_TOPIC_ID\",
    \"status\": \"ACTIVE\",
    \"visibility\": \"PRIVATE\"
  }")
Q4_ID=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["difficulty"]=="HIGH_APPLICATION" and d["difficultyLevel"]==4 and d["topic"]["fullPath"].endswith("Cực trị hàm số"), d; print(d["id"])' "$Q4_JSON")

SEARCH_L4=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" \
  "$BASE_URL/api/v1/questions?difficultyLevel=4&topicId=$PARENT_TOPIC_ID&includeSubTopics=true&educationLevel=THPT&sortBy=difficultyLevel&sortDir=ASC")
python3 -c '
import json, sys
items = json.loads(sys.argv[1])["data"]["items"]
ids = [x["id"] for x in items]
assert "'"$Q4_ID"'" in ids and "'"$Q1_ID"'" not in ids, items
match = [x for x in items if x["id"] == "'"$Q4_ID"'"][0]
assert match["difficultyLevel"] == 4 and match["topic"]["fullPath"].endswith("Cực trị hàm số"), match
' "$SEARCH_L4"
log_pass "Verified Question Difficulty 1..4 (LEVEL_4 & RECOGNITION), auto-subject from Topic, and sub-topic filtering"

echo "=== 3. Verify Topic No-FK Deletion Guard (409 TOPIC_IN_USE) ==="
IN_USE_CODE=$(curl -s -o /dev/null -w '%{http_code}' -X DELETE "$BASE_URL/api/v1/topics/$CHILD_TOPIC_ID" \
  -H "Authorization: Bearer $ADMIN_TOKEN")
[ "$IN_USE_CODE" = "409" ] || fail "Expected 409 TOPIC_IN_USE when deleting referenced topic, got $IN_USE_CODE"
log_pass "Verified 409 TOPIC_IN_USE guard when Topic is referenced by Question"

echo "=== 4. Publish Exam with PRIVATE Question -> Student Comment with Image -> Teacher Inbox & Official Answer ==="
EXAM_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/exams" \
  -H "Authorization: Bearer $TEACHER_TOKEN" -H "Content-Type: application/json" \
  -d "{
    \"title\": \"Đề thi thử $RUN_TAG\",
    \"subject\": \"Toán\",
    \"visibility\": \"PUBLIC\",
    \"sections\": [{
      \"title\": \"Phần 1\",
      \"items\": [{\"mode\": \"EXISTING_QUESTION\", \"questionId\": \"$Q4_ID\"}]
    }]
  }")
EXAM_ID=$(python3 -c 'import json,sys; print(json.loads(sys.argv[1])["data"]["id"])' "$EXAM_JSON")

curl -s -S -f -X PATCH "$BASE_URL/api/v1/exams/$EXAM_ID/status" \
  -H "Authorization: Bearer $TEACHER_TOKEN" -H "Content-Type: application/json" \
  -d '{"status":"PUBLISHED"}' > /dev/null

# Student uploads draft solution image using COMMENT_ATTACHMENT
IMG_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/files/upload?category=COMMENT_ATTACHMENT&visibility=PRIVATE" \
  -H "Authorization: Bearer $STUDENT_TOKEN" \
  -F "file=@$TMP_DIR/student-draft.png;type=image/png")
IMG_FILE_ID=$(python3 -c 'import json,sys; print(json.loads(sys.argv[1])["data"]["id"])' "$IMG_JSON")

# Student posts question comment with image attachment on the PRIVATE question (accessible via PUBLISHED+PUBLIC exam)
ROOT_CMT_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/questions/$Q4_ID/comments" \
  -H "Authorization: Bearer $STUDENT_TOKEN" -H "Content-Type: application/json" \
  -d "{
    \"content\": \"Em làm tới bước xét dấu đạo hàm bị sai, thầy xem giúp em ảnh nháp này ạ!\",
    \"attachments\": [{\"type\":\"image\",\"fileId\":\"$IMG_FILE_ID\",\"alt\":\"Bài nháp\"}]
  }")
ROOT_CMT_ID=$(python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["author"]["role"]=="STUDENT" and len(d["attachments"])==1, d; print(d["id"])' "$ROOT_CMT_JSON")
log_pass "Student uploaded COMMENT_ATTACHMENT PNG & posted Q&A thread on question inside PUBLISHED+PUBLIC exam"

# Student is forbidden from /comments/inbox and /pin
S_INBOX=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $STUDENT_TOKEN" "$BASE_URL/api/v1/comments/inbox")
[ "$S_INBOX" = "403" ] || fail "Student /comments/inbox expected 403, got $S_INBOX"

# Teacher sees unanswered student comment in /comments/inbox
INBOX_JSON=$(curl -s -S -f -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/comments/inbox?resolved=false&questionId=$Q4_ID")
python3 -c '
import json, sys
items = json.loads(sys.argv[1])["data"]["items"]
assert len(items) == 1 and items[0]["id"] == "'"$ROOT_CMT_ID"'", items
assert items[0]["topicFullPath"].endswith("Cực trị hàm số"), items[0]
' "$INBOX_JSON"

# Teacher replies (defaults officialAnswer=true & markResolved=true) and pins thread
REPLY_JSON=$(curl -s -S -f -X POST "$BASE_URL/api/v1/questions/$Q4_ID/comments" \
  -H "Authorization: Bearer $TEACHER_TOKEN" -H "Content-Type: application/json" \
  -d "{
    \"parentId\": \"$ROOT_CMT_ID\",
    \"content\": \"Ở bước 2 em quên nghiệm kép x=1 không đổi dấu nên chỉ có 3 cực trị nhé!\",
    \"officialAnswer\": true,
    \"markResolved\": true
  }")
python3 -c 'import json,sys; d=json.loads(sys.argv[1])["data"]; assert d["officialAnswer"] is True and d["author"]["role"]=="TEACHER", d' "$REPLY_JSON"

curl -s -S -f -X PATCH "$BASE_URL/api/v1/questions/$Q4_ID/comments/$ROOT_CMT_ID/pin" \
  -H "Authorization: Bearer $TEACHER_TOKEN" -H "Content-Type: application/json" \
  -d '{"value":true}' > /dev/null

# Verify GET /questions/{id}/comments returns resolved=true, pinned=true, replyCount=1, previewReplies, and downloadable MinIO image URL
LIST_CMTS=$(curl -s -S -f -H "Authorization: Bearer $STUDENT_TOKEN" "$BASE_URL/api/v1/questions/$Q4_ID/comments")
IMG_URL=$(python3 -c '
import json, sys
items = json.loads(sys.argv[1])["data"]["items"]
assert len(items) == 1, items
c = items[0]
assert c["resolved"] is True and c["pinned"] is True and c["replyCount"] == 1, c
assert len(c["previewReplies"]) == 1 and c["previewReplies"][0]["officialAnswer"] is True, c
url = c["attachments"][0]["resolvedUrl"]
assert url and url.startswith("http"), c["attachments"]
print(url)
' "$LIST_CMTS")

IMG_HTTP=$(curl -s -o /dev/null -w '%{http_code}' "$IMG_URL")
[ "$IMG_HTTP" = "200" ] || fail "Expected comment attachment presigned URL HTTP 200 from MinIO, got $IMG_HTTP"
log_pass "Verified Teacher inbox, official reply, auto-resolve, pin, previewReplies & live MinIO image download (HTTP 200)"

echo "=== 5. Cleanup Test Data ==="
curl -s -S -f -X DELETE -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/questions/$Q4_ID/comments/$ROOT_CMT_ID" > /dev/null
curl -s -S -f -X DELETE -H "Authorization: Bearer $STUDENT_TOKEN" "$BASE_URL/api/v1/files/$IMG_FILE_ID" > /dev/null
curl -s -S -f -X PATCH -H "Authorization: Bearer $TEACHER_TOKEN" -H "Content-Type: application/json" \
  -d '{"status":"ARCHIVED"}' "$BASE_URL/api/v1/exams/$EXAM_ID/status" > /dev/null
curl -s -S -f -X DELETE -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/exams/$EXAM_ID" > /dev/null
curl -s -S -f -X DELETE -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/questions/$Q4_ID" > /dev/null
curl -s -S -f -X DELETE -H "Authorization: Bearer $TEACHER_TOKEN" "$BASE_URL/api/v1/questions/$Q1_ID" > /dev/null
curl -s -S -f -X DELETE -H "Authorization: Bearer $ADMIN_TOKEN" "$BASE_URL/api/v1/topics/$CHILD_TOPIC_ID" > /dev/null
curl -s -S -f -X DELETE -H "Authorization: Bearer $ADMIN_TOKEN" "$BASE_URL/api/v1/topics/$PARENT_TOPIC_ID" > /dev/null
curl -s -S -f -X DELETE -H "Authorization: Bearer $ADMIN_TOKEN" "$BASE_URL/api/v1/topics/$UNI_TOPIC_ID" > /dev/null
log_pass "Cleaned up all Topic, Question, Exam, Comment & Attachment test data"

echo ""
echo "ALL $PASS_COUNT TOPIC, DIFFICULTY & COMMENT INTEGRATION CHECKS PASSED!"
