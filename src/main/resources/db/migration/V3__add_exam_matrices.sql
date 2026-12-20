CREATE SEQUENCE IF NOT EXISTS seq_exam_matrix_numeric_id START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS exam_matrices (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    numeric_id BIGINT NOT NULL UNIQUE,
    title VARCHAR(300) NOT NULL,
    description TEXT,
    subject VARCHAR(100),
    grade VARCHAR(50),
    exam_type VARCHAR(100),
    school_year VARCHAR(50),
    organization VARCHAR(255),
    language VARCHAR(16) NOT NULL DEFAULT 'vi',
    duration_minutes INTEGER,
    total_points NUMERIC(8, 2),
    instructions JSONB,
    closing JSONB,
    sections JSONB NOT NULL,
    expected_single_questions INTEGER NOT NULL DEFAULT 0,
    expected_group_count INTEGER NOT NULL DEFAULT 0,
    expected_total_questions_min INTEGER NOT NULL DEFAULT 0,
    expected_total_questions_max INTEGER,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    owner_id UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_exam_matrices_owner_id ON exam_matrices (owner_id);
CREATE INDEX IF NOT EXISTS idx_exam_matrices_status ON exam_matrices (status);
CREATE INDEX IF NOT EXISTS idx_exam_matrices_subject_grade ON exam_matrices (subject, grade);

-- Truy vết đề thi được sinh từ mẫu ma trận nào (No-FK logic)
ALTER TABLE exams ADD COLUMN IF NOT EXISTS source_matrix_id UUID;
CREATE INDEX IF NOT EXISTS idx_exams_source_matrix_id ON exams (source_matrix_id);

-- Partial composite indexes tối ưu truy vấn ứng viên ma trận
CREATE INDEX IF NOT EXISTS idx_questions_matrix_lookup
    ON questions (status, topic_id, difficulty_level, type)
    WHERE status = 'ACTIVE';

CREATE INDEX IF NOT EXISTS idx_question_groups_matrix_lookup
    ON question_groups (status, topic_id)
    WHERE status = 'ACTIVE';
