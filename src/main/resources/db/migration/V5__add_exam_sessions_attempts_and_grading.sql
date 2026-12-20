CREATE SEQUENCE IF NOT EXISTS seq_exam_session_numeric_id START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS seq_exam_attempt_numeric_id START WITH 1 INCREMENT BY 1;

-- 1. Kỳ thi / giao bài
CREATE TABLE IF NOT EXISTS exam_sessions (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    numeric_id BIGINT NOT NULL UNIQUE,
    exam_id UUID NOT NULL,
    title VARCHAR(300) NOT NULL,
    description TEXT,
    scope_type VARCHAR(30) NOT NULL,
    classroom_id UUID,
    course_id UUID,
    lesson_id UUID,
    open_at TIMESTAMPTZ,
    close_at TIMESTAMPTZ,
    duration_minutes INTEGER NOT NULL,
    late_grace_seconds INTEGER NOT NULL DEFAULT 30,
    max_attempts INTEGER NOT NULL DEFAULT 1,
    score_aggregation VARCHAR(20) NOT NULL DEFAULT 'HIGHEST',
    shuffle_questions BOOLEAN NOT NULL DEFAULT FALSE,
    shuffle_options BOOLEAN NOT NULL DEFAULT FALSE,
    access_password_hash VARCHAR(255),
    result_visibility_policy JSONB,
    grading_policy JSONB,
    exam_snapshot JSONB,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    owner_id UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_exam_sessions_owner_id ON exam_sessions (owner_id);
CREATE INDEX IF NOT EXISTS idx_exam_sessions_exam_id ON exam_sessions (exam_id);
CREATE INDEX IF NOT EXISTS idx_exam_sessions_classroom_status ON exam_sessions (classroom_id, status);
CREATE INDEX IF NOT EXISTS idx_exam_sessions_course_lesson ON exam_sessions (course_id, lesson_id);
CREATE INDEX IF NOT EXISTS idx_exam_sessions_scope_status ON exam_sessions (scope_type, status);

-- 2. Học sinh được giao đích danh hoặc cấp thêm giờ/lượt
CREATE TABLE IF NOT EXISTS exam_session_assignees (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    exam_session_id UUID NOT NULL,
    user_id UUID NOT NULL,
    extra_time_minutes INTEGER NOT NULL DEFAULT 0,
    extra_attempts INTEGER NOT NULL DEFAULT 0,
    assigned_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_exam_session_assignees_session_user
    ON exam_session_assignees (exam_session_id, user_id);
CREATE INDEX IF NOT EXISTS idx_exam_session_assignees_user_id
    ON exam_session_assignees (user_id);

-- 3. Lượt làm bài (EXAM_SESSION & PRACTICE)
CREATE TABLE IF NOT EXISTS exam_attempts (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    numeric_id BIGINT NOT NULL UNIQUE,
    mode VARCHAR(20) NOT NULL,
    exam_id UUID NOT NULL,
    exam_session_id UUID,
    classroom_id UUID,
    course_id UUID,
    lesson_id UUID,
    student_id UUID NOT NULL,
    attempt_number INTEGER NOT NULL DEFAULT 1,
    status VARCHAR(30) NOT NULL DEFAULT 'IN_PROGRESS',
    started_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ,
    submitted_at TIMESTAMPTZ,
    duration_seconds INTEGER,
    shuffle_seed BIGINT,
    paper_snapshot JSONB NOT NULL,
    auto_score NUMERIC(8, 2),
    manual_score NUMERIC(8, 2),
    total_score NUMERIC(8, 2),
    max_score NUMERIC(8, 2) NOT NULL DEFAULT 0,
    grading_status VARCHAR(30) NOT NULL DEFAULT 'NOT_STARTED',
    practice_config JSONB,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_exam_attempts_session_student_status
    ON exam_attempts (exam_session_id, student_id, status);
CREATE INDEX IF NOT EXISTS idx_exam_attempts_student_mode_created
    ON exam_attempts (student_id, mode, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_exam_attempts_due_auto_submit
    ON exam_attempts (status, expires_at)
    WHERE status = 'IN_PROGRESS' AND expires_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_exam_attempts_analytics
    ON exam_attempts (exam_session_id, classroom_id, student_id, total_score)
    WHERE deleted_at IS NULL AND status IN ('AUTO_GRADED', 'GRADED');

-- 4. Đáp án từng câu hỏi trong lượt làm bài (tách @Version riêng)
CREATE TABLE IF NOT EXISTS attempt_answers (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    attempt_id UUID NOT NULL,
    question_id UUID NOT NULL,
    question_order INTEGER NOT NULL DEFAULT 0,
    question_type VARCHAR(30) NOT NULL,
    topic_id UUID,
    difficulty_level INTEGER,
    response_payload JSONB,
    attachment_file_ids JSONB,
    flagged BOOLEAN NOT NULL DEFAULT FALSE,
    auto_score NUMERIC(8, 2),
    manual_score NUMERIC(8, 2),
    final_score NUMERIC(8, 2),
    max_points NUMERIC(8, 2) NOT NULL DEFAULT 0,
    is_correct BOOLEAN,
    grading_status VARCHAR(30) NOT NULL DEFAULT 'UNGRADED',
    teacher_feedback JSONB,
    rubric_scores JSONB,
    graded_by UUID,
    graded_at TIMESTAMPTZ,
    answered_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_attempt_answers_attempt_question
    ON attempt_answers (attempt_id, question_id);
CREATE INDEX IF NOT EXISTS idx_attempt_answers_attempt_grading
    ON attempt_answers (attempt_id, grading_status);
CREATE INDEX IF NOT EXISTS idx_attempt_answers_question_grading
    ON attempt_answers (question_id, grading_status);
CREATE INDEX IF NOT EXISTS idx_attempt_answers_topic_difficulty
    ON attempt_answers (topic_id, difficulty_level);

-- 5. Nhật ký sự kiện làm bài (chống gian lận nhẹ)
CREATE TABLE IF NOT EXISTS attempt_event_logs (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    attempt_id UUID NOT NULL,
    event_type VARCHAR(30) NOT NULL,
    metadata JSONB,
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_attempt_event_logs_attempt_occurred
    ON attempt_event_logs (attempt_id, occurred_at);

-- 6. Nhật ký chấm / điều chỉnh điểm / phúc khảo (append-only)
CREATE TABLE IF NOT EXISTS grading_adjustments (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    attempt_id UUID NOT NULL,
    attempt_answer_id UUID NOT NULL,
    previous_score NUMERIC(8, 2),
    new_score NUMERIC(8, 2) NOT NULL,
    rubric_scores JSONB,
    reason TEXT,
    graded_by UUID NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_grading_adjustments_attempt_id
    ON grading_adjustments (attempt_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_grading_adjustments_answer_id
    ON grading_adjustments (attempt_answer_id, created_at DESC);
