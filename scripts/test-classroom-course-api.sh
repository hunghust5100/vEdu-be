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
  local expected="$4"
  local body="${5:-}"
  local tmp
  tmp=$(mktemp)
  local code
  if [ -n "$body" ]; then
    code=$(curl -s -S -o "$tmp" -w '%{http_code}' -X "$method" "$BASE_URL$path" \
      -H "Authorization: Bearer $token" \
      -H "Content-Type: application/json" \
      -d "$body")
  else
    code=$(curl -s -S -o "$tmp" -w '%{http_code}' -X "$method" "$BASE_URL$path" \
      -H "Authorization: Bearer $token")
  fi
  local resp
  resp=$(cat "$tmp")
  rm -f "$tmp"
  if [ "$code" != "$expected" ]; then
    fail "$method $path expected HTTP $expected, got $code: $resp"
  fi
  printf '%s' "$resp"
}

json_get() {
  python3 -c '
import json, sys
obj = json.loads(sys.argv[1])
for key in sys.argv[2].split("."):
    if isinstance(obj, list):
        obj = obj[int(key)]
    else:
        obj = (obj or {}).get(key)
print("" if obj is None else obj)
' "$1" "$2"
}

wait_for_server
TEACHER_TOKEN=$(login_token "${TEACHER_USER:-teacher}" "${TEACHER_PASS:-teacher}")
STUDENT_TOKEN=$(login_token "${STUDENT_USER:-student}" "${STUDENT_PASS:-student}")
ADMIN_TOKEN=$(login_token "${ADMIN_USER:-admin}" "${ADMIN_PASS:-admin}")
log_pass "Logged in teacher, student, and admin"

# 1. Tạo lớp học & xoay vòng joinCode
CLS_RESP=$(req_json POST "/api/v1/classrooms" "$TEACHER_TOKEN" 201 \
  '{"name":"Toán 12A1 - E2E","subject":"Toán","grade":"12","schoolYear":"2026-2027","joinCodeEnabled":true,"approvalRequired":true,"maxStudents":30}')
CLASSROOM_ID=$(json_get "$CLS_RESP" "data.id")
OLD_CODE=$(json_get "$CLS_RESP" "data.joinCode")
[ -n "$CLASSROOM_ID" ] && [ -n "$OLD_CODE" ] || fail "Missing classroom id or joinCode"
log_pass "Created classroom $CLASSROOM_ID with joinCode $OLD_CODE"

ROTATE_RESP=$(req_json POST "/api/v1/classrooms/$CLASSROOM_ID/join-code/rotate" "$TEACHER_TOKEN" 200)
NEW_CODE=$(json_get "$ROTATE_RESP" "data.joinCode")
[ "$NEW_CODE" != "$OLD_CODE" ] || fail "Join code did not rotate"
log_pass "Rotated joinCode to $NEW_CODE"

# 2. Student xin vào lớp bằng joinCode mới & Teacher duyệt
JOIN_RESP=$(req_json POST "/api/v1/classrooms/join" "$STUDENT_TOKEN" 201 "{\"joinCode\":\"$NEW_CODE\"}")
MEMBER_ID=$(json_get "$JOIN_RESP" "data.id")
JOIN_STATUS=$(json_get "$JOIN_RESP" "data.status")
[ "$JOIN_STATUS" = "PENDING" ] || fail "Expected PENDING status, got $JOIN_STATUS"
log_pass "Student join request created (PENDING)"

APPROVE_RESP=$(req_json PATCH "/api/v1/classrooms/$CLASSROOM_ID/members/$MEMBER_ID" "$TEACHER_TOKEN" 200 '{"status":"ACTIVE"}')
[ "$(json_get "$APPROVE_RESP" "data.status")" = "ACTIVE" ] || fail "Approval did not set ACTIVE"
log_pass "Teacher approved student into classroom"

# 3. Teacher tạo đề thi PRIVATE PUBLISHED để gắn vào bài học
EXAM_RESP=$(req_json POST "/api/v1/exams" "$TEACHER_TOKEN" 201 \
  '{"title":"Đề luyện Hàm số E2E","subject":"Toán","grade":"12","durationMinutes":30,"visibility":"PRIVATE","sections":[{"label":"Phần I","items":[{"mode":"NEW_QUESTION","newQuestion":{"type":"SINGLE_CHOICE","content":[{"type":"text","text":"1+1=?"}],"payload":{"type":"SINGLE_CHOICE","options":[{"key":"A","content":[{"type":"text","text":"1"}]},{"key":"B","content":[{"type":"text","text":"2"}]}]},"answer":{"type":"SINGLE_CHOICE","key":"B"},"defaultPoints":1}}]}]}')
EXAM_ID=$(json_get "$EXAM_RESP" "data.id")
req_json PATCH "/api/v1/exams/$EXAM_ID/status" "$TEACHER_TOKEN" 200 '{"status":"PUBLISHED"}' > /dev/null
log_pass "Created and published PRIVATE exam $EXAM_ID"

# 4. Tạo khóa học -> 2 chương -> 2 bài học (bài 2 khóa theo bài 1)
COURSE_RESP=$(req_json POST "/api/v1/classrooms/$CLASSROOM_ID/courses" "$TEACHER_TOKEN" 201 \
  '{"title":"Khóa Hàm số 12 E2E","description":"Mô tả"}')
COURSE_ID=$(json_get "$COURSE_RESP" "data.id")
CH1_RESP=$(req_json POST "/api/v1/courses/$COURSE_ID/chapters" "$TEACHER_TOKEN" 201 '{"title":"Chương 1: Đạo hàm"}')
CH1_ID=$(json_get "$CH1_RESP" "data.id")
CH2_RESP=$(req_json POST "/api/v1/courses/$COURSE_ID/chapters" "$TEACHER_TOKEN" 201 '{"title":"Chương 2: Cực trị"}')
CH2_ID=$(json_get "$CH2_RESP" "data.id")

L1_RESP=$(req_json POST "/api/v1/courses/$COURSE_ID/chapters/$CH1_ID/lessons" "$TEACHER_TOKEN" 201 '{"title":"Bài 1: Khái niệm","estimatedMinutes":20}')
L1_ID=$(json_get "$L1_RESP" "data.id")
L2_RESP=$(req_json POST "/api/v1/courses/$COURSE_ID/chapters/$CH2_ID/lessons" "$TEACHER_TOKEN" 201 "{\"title\":\"Bài 2: Cực trị\",\"unlockRule\":{\"previousLessonId\":\"$L1_ID\"}}")
L2_ID=$(json_get "$L2_RESP" "data.id")

ITEM1_RESP=$(req_json POST "/api/v1/lessons/$L1_ID/items" "$TEACHER_TOKEN" 201 \
  '{"itemType":"RICH_CONTENT","title":"Lý thuyết","contentBlocks":[{"type":"text","text":"Định nghĩa đạo hàm"}],"required":true}')
ITEM1_ID=$(json_get "$ITEM1_RESP" "data.id")
ITEM2_RESP=$(req_json POST "/api/v1/lessons/$L1_ID/items" "$TEACHER_TOKEN" 201 \
  "{\"itemType\":\"PRACTICE_EXAM\",\"title\":\"Luyện tập cuối bài\",\"examId\":\"$EXAM_ID\",\"practiceConfig\":{\"durationMinutes\":30,\"instantFeedback\":true},\"required\":true}")
ITEM2_ID=$(json_get "$ITEM2_RESP" "data.id")

# Kiểm tra từ chối EXAM_SESSION ở Phase 1
req_json POST "/api/v1/lessons/$L1_ID/items" "$TEACHER_TOKEN" 400 \
  "{\"itemType\":\"EXAM_SESSION\",\"title\":\"Phase 2\",\"examSessionId\":\"$EXAM_ID\"}" > /dev/null

# Publish bài học & khóa học
req_json PATCH "/api/v1/lessons/$L1_ID/status" "$TEACHER_TOKEN" 200 '{"status":"PUBLISHED"}' > /dev/null
req_json PATCH "/api/v1/lessons/$L2_ID/status" "$TEACHER_TOKEN" 200 '{"status":"PUBLISHED"}' > /dev/null
req_json PATCH "/api/v1/courses/$COURSE_ID/status" "$TEACHER_TOKEN" 200 '{"status":"PUBLISHED"}' > /dev/null
log_pass "Built and published course tree with chained unlockRule"

# 5. Kiểm tra Deletion Hooks (409 Conflict)
req_json DELETE "/api/v1/exams/$EXAM_ID" "$TEACHER_TOKEN" 409 > /dev/null
req_json DELETE "/api/v1/classrooms/$CLASSROOM_ID" "$TEACHER_TOKEN" 409 > /dev/null
log_pass "Verified ExamDeletionHook (409) and ClassroomDeletionHook (409)"

# 6. Student kiểm tra bài 2 bị khóa, hoàn thành bài 1 -> mở được bài 2
req_json GET "/api/v1/lessons/$L2_ID" "$STUDENT_TOKEN" 403 > /dev/null
L1_VIEW=$(req_json GET "/api/v1/lessons/$L1_ID" "$STUDENT_TOKEN" 200)
[ "$(json_get "$L1_VIEW" "data.items.1.examBrief.examId")" = "$EXAM_ID" ] || fail "Missing examBrief on lesson item"

P1=$(req_json POST "/api/v1/lessons/$L1_ID/items/$ITEM1_ID/complete" "$STUDENT_TOKEN" 200)
[ "$(json_get "$P1" "data.completionPercent")" = "50" ] || fail "Expected 50% after 1/2 required items"
P2=$(req_json POST "/api/v1/lessons/$L1_ID/items/$ITEM2_ID/complete" "$STUDENT_TOKEN" 200)
[ "$(json_get "$P2" "data.status")" = "COMPLETED" ] || fail "Expected COMPLETED after 2/2 required items"

req_json GET "/api/v1/lessons/$L2_ID" "$STUDENT_TOKEN" 200 > /dev/null
log_pass "Student progress reached 100% and unlocked Lesson 2"

# 7. Teacher xem progress overview & clone khóa học sang lớp 2
OV_RESP=$(req_json GET "/api/v1/courses/$COURSE_ID/progress" "$TEACHER_TOKEN" 200)
[ "$(json_get "$OV_RESP" "data.totalActiveStudents")" = "1" ] || fail "Expected 1 active student in overview"

CLS2_RESP=$(req_json POST "/api/v1/classrooms" "$TEACHER_TOKEN" 201 '{"name":"Toán 12A2 - Clone","subject":"Toán","grade":"12"}')
CLS2_ID=$(json_get "$CLS2_RESP" "data.id")
CLONE_RESP=$(req_json POST "/api/v1/courses/$COURSE_ID/clone" "$TEACHER_TOKEN" 201 "{\"targetClassroomId\":\"$CLS2_ID\",\"newTitle\":\"Khóa 12A2\"}")
CLONE_ID=$(json_get "$CLONE_RESP" "data.id")
CLONED_L1=$(json_get "$CLONE_RESP" "data.chapters.0.lessons.0.id")
CLONED_L2_PREV=$(json_get "$CLONE_RESP" "data.chapters.1.lessons.0.unlockRule.previousLessonId")
[ "$CLONED_L2_PREV" = "$CLONED_L1" ] || fail "Cloned unlockRule.previousLessonId was not remapped"
log_pass "Verified progress overview and deep course clone with remapped unlockRule"

# Cleanup test resources (ADMIN/Teacher)
req_json DELETE "/api/v1/courses/$CLONE_ID" "$ADMIN_TOKEN" 200 > /dev/null
req_json DELETE "/api/v1/classrooms/$CLS2_ID" "$ADMIN_TOKEN" 200 > /dev/null
req_json DELETE "/api/v1/courses/$COURSE_ID" "$ADMIN_TOKEN" 200 > /dev/null
req_json DELETE "/api/v1/classrooms/$CLASSROOM_ID" "$ADMIN_TOKEN" 200 > /dev/null
req_json DELETE "/api/v1/exams/$EXAM_ID" "$ADMIN_TOKEN" 200 > /dev/null
log_pass "Cleaned up E2E test resources"

printf '\nALL %d CLASSROOM & COURSE E2E CHECKS PASSED!\n' "$PASS_COUNT"
