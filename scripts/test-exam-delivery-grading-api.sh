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

# 1. Tạo lớp học & duyệt học sinh vào lớp
CLS_RESP=$(req_json POST "/api/v1/classrooms" "$TEACHER_TOKEN" 201 \
  '{"name":"Lớp Thi Thử 12A - P2 E2E","subject":"Toán","grade":"12","schoolYear":"2026-2027","joinCodeEnabled":true,"approvalRequired":true,"maxStudents":30}')
CLASSROOM_ID=$(json_get "$CLS_RESP" "data.id")
JOIN_CODE=$(json_get "$CLS_RESP" "data.joinCode")
JOIN_RESP=$(req_json POST "/api/v1/classrooms/join" "$STUDENT_TOKEN" 201 "{\"joinCode\":\"$JOIN_CODE\"}")
MEMBER_ID=$(json_get "$JOIN_RESP" "data.id")
req_json PATCH "/api/v1/classrooms/$CLASSROOM_ID/members/$MEMBER_ID" "$TEACHER_TOKEN" 200 '{"status":"ACTIVE"}' > /dev/null
log_pass "Created classroom $CLASSROOM_ID and approved student"

# 2. Tạo đề thi PRIVATE gồm đủ 7 loại câu hỏi (có rubric bí mật & lời giải bí mật)
EXAM_RESP=$(req_json POST "/api/v1/exams" "$TEACHER_TOKEN" 201 '{
  "title":"Đề 7 Loại Câu Hỏi P2 E2E",
  "subject":"Toán",
  "grade":"12",
  "durationMinutes":45,
  "visibility":"PRIVATE",
  "sections":[
    {
      "label":"Phần I",
      "title":"Tổng hợp 7 loại",
      "items":[
        {
          "mode":"NEW_QUESTION",
          "newQuestion":{
            "type":"SINGLE_CHOICE",
            "content":[{"type":"text","text":"1+1=?"}],
            "payload":{"type":"SINGLE_CHOICE","options":[{"key":"A","content":[{"type":"text","text":"1"}]},{"key":"B","content":[{"type":"text","text":"2"}]}]},
            "answer":{"type":"SINGLE_CHOICE","key":"B"},
            "solution":[{"type":"text","text":"SECRET_SOL_SC"}],
            "defaultPoints":1.0,
            "difficulty":"RECOGNITION"
          }
        },
        {
          "mode":"NEW_QUESTION",
          "newQuestion":{
            "type":"TRUE_FALSE",
            "content":[{"type":"text","text":"2 là số nguyên tố chẵn duy nhất."}],
            "answer":{"type":"TRUE_FALSE","value":true},
            "defaultPoints":1.0,
            "difficulty":"RECOGNITION"
          }
        },
        {
          "mode":"NEW_QUESTION",
          "newQuestion":{
            "type":"MULTIPLE_CHOICE",
            "content":[{"type":"text","text":"Chọn các số nguyên tố:"}],
            "payload":{"type":"MULTIPLE_CHOICE","options":[{"key":"A","content":[{"type":"text","text":"2"}]},{"key":"B","content":[{"type":"text","text":"4"}]},{"key":"C","content":[{"type":"text","text":"5"}]}]},
            "answer":{"type":"MULTIPLE_CHOICE","keys":["A","C"]},
            "defaultPoints":1.0,
            "difficulty":"COMPREHENSION"
          }
        },
        {
          "mode":"NEW_QUESTION",
          "newQuestion":{
            "type":"TRUE_FALSE_MULTI",
            "content":[{"type":"text","text":"Xét 4 mệnh đề:"}],
            "payload":{"type":"TRUE_FALSE_MULTI","statements":[{"key":"a","content":[{"type":"text","text":"Ý a"}]},{"key":"b","content":[{"type":"text","text":"Ý b"}]},{"key":"c","content":[{"type":"text","text":"Ý c"}]},{"key":"d","content":[{"type":"text","text":"Ý d"}]}]},
            "answer":{"type":"TRUE_FALSE_MULTI","values":{"a":true,"b":false,"c":true,"d":false}},
            "defaultPoints":1.0,
            "difficulty":"COMPREHENSION"
          }
        },
        {
          "mode":"NEW_QUESTION",
          "newQuestion":{
            "type":"SHORT_ANSWER",
            "content":[{"type":"text","text":"Số Pi làm tròn 2 chữ số?"}],
            "payload":{"type":"SHORT_ANSWER","numericTolerance":0.01,"trimWhitespace":true},
            "answer":{"type":"SHORT_ANSWER","value":"3.14"},
            "defaultPoints":1.0,
            "difficulty":"APPLICATION"
          }
        },
        {
          "mode":"NEW_QUESTION",
          "newQuestion":{
            "type":"DRAG_AND_DROP",
            "content":[{"type":"text","text":"Nước sôi ở [[blank:1]] và đóng băng ở [[blank:2]]."}],
            "payload":{"type":"DRAG_AND_DROP","blanks":[{"key":"1","label":"Sôi"},{"key":"2","label":"Đóng băng"}],"choices":[{"key":"c1","content":[{"type":"text","text":"100C"}]},{"key":"c2","content":[{"type":"text","text":"0C"}]},{"key":"c3","content":[{"type":"text","text":"50C"}]}],"allowReuseChoice":false},
            "answer":{"type":"DRAG_AND_DROP","mappings":{"1":"c1","2":"c2"}},
            "defaultPoints":1.0,
            "difficulty":"APPLICATION"
          }
        },
        {
          "mode":"NEW_QUESTION",
          "newQuestion":{
            "type":"ESSAY",
            "content":[{"type":"text","text":"Chứng minh định lý:"}],
            "payload":{"type":"ESSAY","parts":[{"label":"a","content":[{"type":"text","text":"Trình bày"}],"answer":[{"type":"text","text":"SECRET_PART_ANS"}],"solution":[{"type":"text","text":"SECRET_PART_SOL"}],"points":4.0}],"rubric":[{"criterion":[{"type":"text","text":"SECRET_RUBRIC_1"}],"points":2.0},{"criterion":[{"type":"text","text":"SECRET_RUBRIC_2"}],"points":2.0}]},
            "answer":{"type":"ESSAY","content":[{"type":"text","text":"SECRET_ESSAY_ANS"}]},
            "solution":[{"type":"text","text":"SECRET_ESSAY_SOL"}],
            "defaultPoints":4.0,
            "difficulty":"HIGH_APPLICATION"
          }
        }
      ]
    }
  ]
}')
EXAM_ID=$(json_get "$EXAM_RESP" "data.id")
req_json PATCH "/api/v1/exams/$EXAM_ID/status" "$TEACHER_TOKEN" 200 '{"status":"PUBLISHED"}' > /dev/null
log_pass "Created and published PRIVATE exam $EXAM_ID with all 7 question types"

# Extract questionIds by type
Q_IDS_JSON=$(python3 -c '
import json, sys
data = json.loads(sys.argv[1])["data"]
by_type = {}
for item in data["sections"][0]["items"]:
    q = item["question"]
    by_type[q["type"]] = q["id"]
print(json.dumps(by_type))
' "$EXAM_RESP")
Q_SC=$(json_get "$Q_IDS_JSON" "SINGLE_CHOICE")
Q_TF=$(json_get "$Q_IDS_JSON" "TRUE_FALSE")
Q_MC=$(json_get "$Q_IDS_JSON" "MULTIPLE_CHOICE")
Q_TFM=$(json_get "$Q_IDS_JSON" "TRUE_FALSE_MULTI")
Q_SA=$(json_get "$Q_IDS_JSON" "SHORT_ANSWER")
Q_DD=$(json_get "$Q_IDS_JSON" "DRAG_AND_DROP")
Q_ES=$(json_get "$Q_IDS_JSON" "ESSAY")

# 3. Tạo khóa học -> chương -> bài học & gắn PRACTICE_EXAM + EXAM_SESSION
COURSE_RESP=$(req_json POST "/api/v1/classrooms/$CLASSROOM_ID/courses" "$TEACHER_TOKEN" 201 '{"title":"Khóa Thi Thử P2"}')
COURSE_ID=$(json_get "$COURSE_RESP" "data.id")
CH_RESP=$(req_json POST "/api/v1/courses/$COURSE_ID/chapters" "$TEACHER_TOKEN" 201 '{"title":"Chương 1"}')
CH_ID=$(json_get "$CH_RESP" "data.id")
L1_RESP=$(req_json POST "/api/v1/courses/$COURSE_ID/chapters/$CH_ID/lessons" "$TEACHER_TOKEN" 201 '{"title":"Bài 1"}')
L1_ID=$(json_get "$L1_RESP" "data.id")
ITEM_PRAC_RESP=$(req_json POST "/api/v1/lessons/$L1_ID/items" "$TEACHER_TOKEN" 201 \
  "{\"itemType\":\"PRACTICE_EXAM\",\"title\":\"Luyện tập đề 7 loại\",\"examId\":\"$EXAM_ID\",\"practiceConfig\":{\"durationMinutes\":30,\"instantFeedback\":true},\"required\":true}")
ITEM_PRAC_ID=$(json_get "$ITEM_PRAC_RESP" "data.id")

# Tạo & Publish ExamSession (có password + MANUAL_PUBLISH)
SESSION_RESP=$(req_json POST "/api/v1/exam-sessions" "$TEACHER_TOKEN" 201 "{
  \"examId\":\"$EXAM_ID\",
  \"title\":\"Kỳ Thi Giữa Kỳ P2 E2E\",
  \"scopeType\":\"CLASSROOM\",
  \"classroomId\":\"$CLASSROOM_ID\",
  \"courseId\":\"$COURSE_ID\",
  \"lessonId\":\"$L1_ID\",
  \"durationMinutes\":45,
  \"maxAttempts\":2,
  \"scoreAggregation\":\"HIGHEST\",
  \"accessPassword\":\"secret123\",
  \"resultVisibilityPolicy\":{\"when\":\"MANUAL_PUBLISH\",\"showScore\":true,\"showCorrectness\":true,\"showCorrectAnswer\":true,\"showSolution\":true}
}")
SESSION_ID=$(json_get "$SESSION_RESP" "data.id")
req_json PATCH "/api/v1/exam-sessions/$SESSION_ID/status" "$TEACHER_TOKEN" 200 '{"status":"PUBLISHED"}' > /dev/null

# Gắn EXAM_SESSION vào LessonItem
req_json POST "/api/v1/lessons/$L1_ID/items" "$TEACHER_TOKEN" 201 \
  "{\"itemType\":\"EXAM_SESSION\",\"title\":\"Kiểm tra giữa kỳ\",\"examSessionId\":\"$SESSION_ID\",\"required\":false}" > /dev/null

req_json PATCH "/api/v1/lessons/$L1_ID/status" "$TEACHER_TOKEN" 200 '{"status":"PUBLISHED"}' > /dev/null
req_json PATCH "/api/v1/courses/$COURSE_ID/status" "$TEACHER_TOKEN" 200 '{"status":"PUBLISHED"}' > /dev/null
log_pass "Published ExamSession $SESSION_ID (password + MANUAL_PUBLISH) and attached to LessonItem"

# 4. Kiểm tra Deletion Hooks (409)
req_json DELETE "/api/v1/exams/$EXAM_ID" "$TEACHER_TOKEN" 409 > /dev/null
req_json DELETE "/api/v1/exam-sessions/$SESSION_ID" "$TEACHER_TOKEN" 409 > /dev/null
log_pass "Verified ExamDeletionHook (409) and ExamSessionDeletionHook (409)"

# 5. Student luyện tập PRACTICE với instantFeedback + auto-complete LessonProgress
PRAC_START=$(req_json POST "/api/v1/practice/exams/$EXAM_ID/attempts" "$STUDENT_TOKEN" 201 \
  "{\"classroomId\":\"$CLASSROOM_ID\",\"courseId\":\"$COURSE_ID\",\"lessonId\":\"$L1_ID\",\"config\":{\"durationMinutes\":30,\"instantFeedback\":true}}")
PRAC_ID=$(json_get "$PRAC_START" "data.id")
CHECK_RESP=$(req_json POST "/api/v1/attempts/$PRAC_ID/answers/$Q_SC/check" "$STUDENT_TOKEN" 200 \
  '{"response":{"type":"SINGLE_CHOICE","key":"B"}}')
[ "$(json_get "$CHECK_RESP" "data.correct")" = "True" ] || fail "Expected instant feedback correct=True"
req_json POST "/api/v1/attempts/$PRAC_ID/submit" "$STUDENT_TOKEN" 200 > /dev/null
PROGRESS_RESP=$(req_json GET "/api/v1/lessons/$L1_ID" "$STUDENT_TOKEN" 200)
[ "$(json_get "$PROGRESS_RESP" "data.progressStatus")" = "COMPLETED" ] || fail "Expected LessonProgress auto-completed after practice submit (got $(json_get "$PROGRESS_RESP" "data.progressStatus"))"
log_pass "Verified PRACTICE instantFeedback and CourseAttemptCompletionHook auto-complete"

# 6. Student vào thi EXAM_SESSION: sai mật khẩu (403) -> đúng mật khẩu -> kiểm tra KHÔNG lộ đáp án/rubric
req_json GET "/api/v1/exam-sessions/$SESSION_ID/eligibility" "$STUDENT_TOKEN" 200 > /dev/null
req_json POST "/api/v1/exam-sessions/$SESSION_ID/attempts" "$STUDENT_TOKEN" 403 '{"accessPassword":"wrong"}' > /dev/null
ATT_START=$(req_json POST "/api/v1/exam-sessions/$SESSION_ID/attempts" "$STUDENT_TOKEN" 201 \
  '{"accessPassword":"secret123"}')
ATTEMPT_ID=$(json_get "$ATT_START" "data.id")

# Verify NO secret tokens leaked in paper JSON
python3 -c '
import sys
paper = sys.argv[1]
for token in ["SECRET_SOL_SC", "SECRET_PART_ANS", "SECRET_PART_SOL", "SECRET_RUBRIC_1", "SECRET_RUBRIC_2", "SECRET_ESSAY_ANS", "SECRET_ESSAY_SOL", "answerKey"]:
    if token in paper:
        raise SystemExit(f"SECURITY LEAK: found {token} in student paper response!")
' "$ATT_START"
log_pass "Verified wrong password (403), entry with right password, and zero answer/rubric leak"

# 7. Autosave cả 7 câu (TRUE_FALSE_MULTI đúng 3/4 -> MOET 0.50; SHORT_ANSWER dùng dấu phẩy '3,14' -> 1.00)
req_json PUT "/api/v1/attempts/$ATTEMPT_ID/answers" "$STUDENT_TOKEN" 200 "{
  \"answers\":[
    {\"questionId\":\"$Q_SC\",\"response\":{\"type\":\"SINGLE_CHOICE\",\"key\":\"B\"}},
    {\"questionId\":\"$Q_TF\",\"response\":{\"type\":\"TRUE_FALSE\",\"value\":true}},
    {\"questionId\":\"$Q_MC\",\"response\":{\"type\":\"MULTIPLE_CHOICE\",\"keys\":[\"A\",\"C\"]}},
    {\"questionId\":\"$Q_TFM\",\"response\":{\"type\":\"TRUE_FALSE_MULTI\",\"values\":{\"a\":true,\"b\":false,\"c\":true,\"d\":true}}},
    {\"questionId\":\"$Q_SA\",\"response\":{\"type\":\"SHORT_ANSWER\",\"value\":\"3,14\"}},
    {\"questionId\":\"$Q_DD\",\"response\":{\"type\":\"DRAG_AND_DROP\",\"mappings\":{\"1\":\"c1\",\"2\":\"c2\"}}},
    {\"questionId\":\"$Q_ES\",\"response\":{\"type\":\"ESSAY\",\"text\":\"Bài chứng minh của học sinh.\"}}
  ]
}" > /dev/null

# Ghi log sự kiện chống gian lận nhẹ
req_json POST "/api/v1/attempts/$ATTEMPT_ID/events" "$STUDENT_TOKEN" 200 '{"eventType":"TAB_SWITCH"}' > /dev/null

# Nộp bài 2 lần (idempotent)
SUB1=$(req_json POST "/api/v1/attempts/$ATTEMPT_ID/submit" "$STUDENT_TOKEN" 200)
SUB2=$(req_json POST "/api/v1/attempts/$ATTEMPT_ID/submit" "$STUDENT_TOKEN" 200)
[ "$(json_get "$SUB1" "data.id")" = "$(json_get "$SUB2" "data.id")" ] || fail "Submit not idempotent"
[ "$(json_get "$SUB1" "data.status")" = "PENDING_MANUAL_GRADING" ] || fail "Expected PENDING_MANUAL_GRADING"

# MANUAL_PUBLISH: học sinh chưa được xem kết quả
req_json GET "/api/v1/attempts/$ATTEMPT_ID/result" "$STUDENT_TOKEN" 403 > /dev/null
log_pass "Verified autosave (7 types), event log, idempotent submit, and 403 GRADING_RESULT_HIDDEN"

# 8. Teacher hàng đợi chấm + chấm ẩn danh theo từng câu hỏi + chấm rubric + phúc khảo + publish
QUEUE_RESP=$(req_json GET "/api/v1/grading/queue?examSessionId=$SESSION_ID" "$TEACHER_TOKEN" 200)
[ "$(json_get "$QUEUE_RESP" "data.totalElements")" = "1" ] || fail "Expected 1 item in grading queue"

ANON_RESP=$(req_json GET "/api/v1/grading/sessions/$SESSION_ID/questions/$Q_ES?anonymous=true" "$TEACHER_TOKEN" 200)
[ "$(json_get "$ANON_RESP" "data.0.studentId")" = "" ] || fail "Expected studentId masked when anonymous=true"
[ "$(json_get "$ANON_RESP" "data.0.studentDisplayLabel")" = "Thí sinh #1" ] || fail "Expected anonymous label Thí sinh #1"
ESSAY_ANSWER_ID=$(json_get "$ANON_RESP" "data.0.answerId")

# Chấm lần đầu: rubric 1.5 + 1.5 = 3.0 -> auto 5.50 (1+1+1+0.5+1+1) + manual 3.00 = 8.50
GRADE1=$(req_json PUT "/api/v1/grading/attempts/$ATTEMPT_ID/answers/$ESSAY_ANSWER_ID" "$TEACHER_TOKEN" 200 \
  '{"score":3.0,"rubricScores":[{"rubricIndex":0,"awardedPoints":1.5,"comment":"Tốt"},{"rubricIndex":1,"awardedPoints":1.5,"comment":"Ổn"}],"teacherFeedback":[{"type":"text","text":"Khá tốt"}],"reason":"Chấm lần đầu"}')
[ "$(json_get "$GRADE1" "data.status")" = "GRADED" ] || fail "Expected GRADED after grading essay"
[ "$(json_get "$GRADE1" "data.autoScore")" = "5.5" ] || [ "$(json_get "$GRADE1" "data.autoScore")" = "5.50" ] || fail "Expected autoScore 5.50, got $(json_get "$GRADE1" "data.autoScore")"
[ "$(json_get "$GRADE1" "data.totalScore")" = "8.5" ] || [ "$(json_get "$GRADE1" "data.totalScore")" = "8.50" ] || fail "Expected totalScore 8.50, got $(json_get "$GRADE1" "data.totalScore")"

# Phúc khảo lên 3.5 -> totalScore 9.00
GRADE2=$(req_json PUT "/api/v1/grading/attempts/$ATTEMPT_ID/answers/$ESSAY_ANSWER_ID" "$TEACHER_TOKEN" 200 \
  '{"score":3.5,"rubricScores":[{"rubricIndex":0,"awardedPoints":2.0,"comment":"Đầy đủ"},{"rubricIndex":1,"awardedPoints":1.5,"comment":"Khá"}],"reason":"Phúc khảo nâng điểm"}')
[ "$(json_get "$GRADE2" "data.totalScore")" = "9.0" ] || [ "$(json_get "$GRADE2" "data.totalScore")" = "9.00" ] || fail "Expected totalScore 9.00"

ADJ_RESP=$(req_json GET "/api/v1/grading/attempts/$ATTEMPT_ID/adjustments" "$TEACHER_TOKEN" 200)
ADJ_LEN=$(python3 -c 'import json,sys; print(len(json.loads(sys.argv[1])["data"]))' "$ADJ_RESP")
[ "$ADJ_LEN" = "2" ] || fail "Expected 2 GradingAdjustment records, got $ADJ_LEN"

# Công bố điểm hàng loạt
PUB_RESP=$(req_json POST "/api/v1/grading/sessions/$SESSION_ID/publish" "$TEACHER_TOKEN" 200)
[ "$(json_get "$PUB_RESP" "data.publishedCount")" = "1" ] || fail "Expected publishedCount=1"

# Học sinh xem được kết quả đầy đủ sau publish
STU_RES=$(req_json GET "/api/v1/attempts/$ATTEMPT_ID/result" "$STUDENT_TOKEN" 200)
[ "$(json_get "$STU_RES" "data.totalScore")" = "9.0" ] || [ "$(json_get "$STU_RES" "data.totalScore")" = "9.00" ] || fail "Expected student sees 9.00"
log_pass "Verified anonymous grading, rubric scoring (MOET 0.50 + comma decimal 3,14), appeal adjustments, and bulk publish"

# 9. Kiểm tra Scoreboard, Analytics cá nhân, Item Analysis & Classroom Gradebook
SB_RESP=$(req_json GET "/api/v1/exam-sessions/$SESSION_ID/scoreboard" "$TEACHER_TOKEN" 200)
[ "$(json_get "$SB_RESP" "data.totalParticipants")" = "1" ] || fail "Expected 1 participant in scoreboard"

MY_AN=$(req_json GET "/api/v1/analytics/my/summary" "$STUDENT_TOKEN" 200)
[ "$(json_get "$MY_AN" "data.totalCompletedAttempts")" != "0" ] || fail "Expected completed attempts in student summary"

SES_AN=$(req_json GET "/api/v1/analytics/exam-sessions/$SESSION_ID" "$TEACHER_TOKEN" 200)
[ "$(json_get "$SES_AN" "data.gradedAttempts")" = "1" ] || fail "Expected gradedAttempts=1 in session analytics"
ITEM_COUNT=$(python3 -c 'import json,sys; print(len(json.loads(sys.argv[1])["data"]["itemAnalysis"]))' "$SES_AN")
[ "$ITEM_COUNT" = "7" ] || fail "Expected 7 items in itemAnalysis, got $ITEM_COUNT"

GB_RESP=$(req_json GET "/api/v1/analytics/classrooms/$CLASSROOM_ID/gradebook" "$TEACHER_TOKEN" 200)
[ "$(json_get "$GB_RESP" "data.students.0.averagePercent")" = "90.0" ] || [ "$(json_get "$GB_RESP" "data.students.0.averagePercent")" = "90.00" ] || fail "Expected 90.00% in gradebook, got $(json_get "$GB_RESP" "data.students.0.averagePercent")"
log_pass "Verified Scoreboard, Student Analytics, Item Analysis (7 items), and Classroom Gradebook (90.00%)"

# 10. Cleanup (chú ý AttemptExamSessionDeletionHook giữ soft-delete được vì chưa xóa cứng; xóa course -> classroom -> exam nếu không bị chặn)
# Thử xóa course trước (gỡ tham chiếu), sau đó giữ log sạch
req_json DELETE "/api/v1/courses/$COURSE_ID" "$ADMIN_TOKEN" 200 > /dev/null
log_pass "Cleaned up course resource (exam/session with submitted attempts remain protected by deletion hooks)"

printf '\nALL %d EXAM DELIVERY & GRADING E2E CHECKS PASSED!\n' "$PASS_COUNT"
