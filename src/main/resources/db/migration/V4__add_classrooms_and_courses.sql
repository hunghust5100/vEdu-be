CREATE SEQUENCE IF NOT EXISTS seq_classroom_numeric_id START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS seq_course_numeric_id START WITH 1 INCREMENT BY 1;

-- 1. Lớp học
CREATE TABLE IF NOT EXISTS classrooms (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    numeric_id BIGINT NOT NULL UNIQUE,
    name VARCHAR(255) NOT NULL,
    code VARCHAR(60),
    subject VARCHAR(100),
    grade VARCHAR(50),
    school_year VARCHAR(50),
    description TEXT,
    cover_file_id UUID,
    join_code VARCHAR(16),
    join_code_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    approval_required BOOLEAN NOT NULL DEFAULT TRUE,
    max_students INTEGER,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    owner_id UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_classrooms_join_code_active
    ON classrooms (join_code)
    WHERE status <> 'DELETED' AND join_code IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_classrooms_owner_id ON classrooms (owner_id);
CREATE INDEX IF NOT EXISTS idx_classrooms_status ON classrooms (status);
CREATE INDEX IF NOT EXISTS idx_classrooms_subject_grade ON classrooms (subject, grade);

-- 2. Thành viên lớp học
CREATE TABLE IF NOT EXISTS classroom_members (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    classroom_id UUID NOT NULL,
    user_id UUID NOT NULL,
    member_role VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    joined_at TIMESTAMPTZ,
    approved_by UUID,
    removed_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_classroom_members_live
    ON classroom_members (classroom_id, user_id)
    WHERE status IN ('PENDING', 'ACTIVE');
CREATE INDEX IF NOT EXISTS idx_classroom_members_user_status
    ON classroom_members (user_id, status);
CREATE INDEX IF NOT EXISTS idx_classroom_members_classroom_role_status
    ON classroom_members (classroom_id, member_role, status);

-- 3. Khóa học trong lớp
CREATE TABLE IF NOT EXISTS courses (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    numeric_id BIGINT NOT NULL UNIQUE,
    classroom_id UUID NOT NULL,
    title VARCHAR(300) NOT NULL,
    description TEXT,
    cover_file_id UUID,
    order_index INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    owner_id UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_courses_classroom_status_order
    ON courses (classroom_id, status, order_index);
CREATE INDEX IF NOT EXISTS idx_courses_owner_id ON courses (owner_id);

-- 4. Chương trong khóa học
CREATE TABLE IF NOT EXISTS course_chapters (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    course_id UUID NOT NULL,
    title VARCHAR(300) NOT NULL,
    description TEXT,
    order_index INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_course_chapters_course_status_order
    ON course_chapters (course_id, status, order_index);

-- 5. Bài học trong chương
CREATE TABLE IF NOT EXISTS lessons (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    course_id UUID NOT NULL,
    chapter_id UUID NOT NULL,
    title VARCHAR(300) NOT NULL,
    summary TEXT,
    order_index INTEGER NOT NULL DEFAULT 0,
    estimated_minutes INTEGER,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    unlock_rule JSONB,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_lessons_chapter_status_order
    ON lessons (chapter_id, status, order_index);
CREATE INDEX IF NOT EXISTS idx_lessons_course_status
    ON lessons (course_id, status);

-- 6. Mục nội dung / Đề thi trong bài học
CREATE TABLE IF NOT EXISTS lesson_items (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    lesson_id UUID NOT NULL,
    item_type VARCHAR(30) NOT NULL,
    title VARCHAR(300) NOT NULL,
    order_index INTEGER NOT NULL DEFAULT 0,
    content_blocks JSONB,
    file_id UUID,
    exam_id UUID,
    exam_session_id UUID,
    practice_config JSONB,
    is_required BOOLEAN NOT NULL DEFAULT TRUE,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_lesson_items_lesson_order
    ON lesson_items (lesson_id, order_index)
    WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_lesson_items_exam_id
    ON lesson_items (exam_id)
    WHERE deleted_at IS NULL AND exam_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_lesson_items_exam_session_id
    ON lesson_items (exam_session_id)
    WHERE deleted_at IS NULL AND exam_session_id IS NOT NULL;

-- 7. Tiến độ học tập theo bài học của học sinh
CREATE TABLE IF NOT EXISTS lesson_progress (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    lesson_id UUID NOT NULL,
    course_id UUID NOT NULL,
    classroom_id UUID NOT NULL,
    student_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
    completed_item_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    completion_percent INTEGER NOT NULL DEFAULT 0,
    last_accessed_at TIMESTAMPTZ,
    completed_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_lesson_progress_lesson_student
    ON lesson_progress (lesson_id, student_id);
CREATE INDEX IF NOT EXISTS idx_lesson_progress_course_student
    ON lesson_progress (course_id, student_id);
CREATE INDEX IF NOT EXISTS idx_lesson_progress_classroom_student
    ON lesson_progress (classroom_id, student_id);
