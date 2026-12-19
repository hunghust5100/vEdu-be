-- Baseline schema for backend-service (100% No-FK + Hybrid ID + JSONB)
-- Idempotent so it can run safely on both fresh databases and existing dev databases.

CREATE SEQUENCE IF NOT EXISTS seq_exam_numeric_id START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS seq_question_group_numeric_id START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE IF NOT EXISTS seq_question_numeric_id START WITH 1 INCREMENT BY 1;

CREATE TABLE IF NOT EXISTS users (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    username VARCHAR(50) NOT NULL,
    email VARCHAR(150) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    phone_number VARCHAR(20),
    avatar_url VARCHAR(500),
    date_of_birth DATE,
    role VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    last_login_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_users_role ON users (role);
CREATE INDEX IF NOT EXISTS idx_users_status ON users (status);

CREATE TABLE IF NOT EXISTS topics (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    code VARCHAR(140) NOT NULL,
    education_level VARCHAR(30) NOT NULL,
    subject VARCHAR(100) NOT NULL,
    name VARCHAR(150) NOT NULL,
    parent_id UUID,
    depth INTEGER NOT NULL DEFAULT 0,
    full_path VARCHAR(500) NOT NULL,
    description TEXT,
    sort_order INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL,
    owner_id UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_topics_level_subject ON topics (education_level, subject);
CREATE INDEX IF NOT EXISTS idx_topics_parent_id ON topics (parent_id);
CREATE INDEX IF NOT EXISTS idx_topics_status ON topics (status);

CREATE TABLE IF NOT EXISTS questions (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    numeric_id BIGINT NOT NULL UNIQUE,
    type VARCHAR(30) NOT NULL,
    content JSONB NOT NULL,
    payload JSONB NOT NULL,
    answer JSONB,
    solution JSONB,
    default_points NUMERIC(8, 2),
    subject VARCHAR(100),
    grade VARCHAR(50),
    difficulty VARCHAR(30),
    difficulty_level INTEGER,
    topic_id UUID,
    tags JSONB,
    plain_text TEXT,
    status VARCHAR(30) NOT NULL,
    visibility VARCHAR(20) NOT NULL,
    owner_id UUID NOT NULL,
    source_meta JSONB,
    ocr_flags JSONB,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_questions_type ON questions (type);
CREATE INDEX IF NOT EXISTS idx_questions_owner_id ON questions (owner_id);
CREATE INDEX IF NOT EXISTS idx_questions_status ON questions (status);
CREATE INDEX IF NOT EXISTS idx_questions_subject_grade ON questions (subject, grade);
CREATE INDEX IF NOT EXISTS idx_questions_difficulty ON questions (difficulty);
CREATE INDEX IF NOT EXISTS idx_questions_difficulty_level ON questions (difficulty_level);
CREATE INDEX IF NOT EXISTS idx_questions_topic_id ON questions (topic_id);

CREATE TABLE IF NOT EXISTS question_groups (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    numeric_id BIGINT NOT NULL UNIQUE,
    label VARCHAR(120),
    title VARCHAR(255),
    introduction JSONB NOT NULL,
    default_points NUMERIC(8, 2),
    subject VARCHAR(100),
    grade VARCHAR(50),
    topic_id UUID,
    tags JSONB,
    plain_text TEXT,
    status VARCHAR(30) NOT NULL,
    visibility VARCHAR(20) NOT NULL,
    owner_id UUID NOT NULL,
    source_meta JSONB,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_question_groups_owner_id ON question_groups (owner_id);
CREATE INDEX IF NOT EXISTS idx_question_groups_status ON question_groups (status);
CREATE INDEX IF NOT EXISTS idx_question_groups_subject_grade ON question_groups (subject, grade);
CREATE INDEX IF NOT EXISTS idx_question_groups_topic_id ON question_groups (topic_id);

CREATE TABLE IF NOT EXISTS question_group_items (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    group_id UUID NOT NULL,
    question_id UUID NOT NULL,
    order_index INTEGER NOT NULL,
    points_override NUMERIC(8, 2),
    CONSTRAINT uk_question_group_items_group_question UNIQUE (group_id, question_id)
);

CREATE INDEX IF NOT EXISTS idx_question_group_items_group_order ON question_group_items (group_id, order_index);
CREATE INDEX IF NOT EXISTS idx_question_group_items_question_id ON question_group_items (question_id);

CREATE TABLE IF NOT EXISTS exams (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    numeric_id BIGINT NOT NULL UNIQUE,
    title VARCHAR(300) NOT NULL,
    subject VARCHAR(100),
    grade VARCHAR(50),
    exam_type VARCHAR(100),
    exam_code VARCHAR(60),
    school_year VARCHAR(50),
    organization VARCHAR(255),
    language VARCHAR(16) NOT NULL DEFAULT 'vi',
    duration_minutes INTEGER,
    total_points NUMERIC(8, 2),
    total_questions INTEGER NOT NULL DEFAULT 0,
    instructions JSONB,
    closing JSONB,
    source_file_id UUID,
    source_pages INTEGER,
    has_answers BOOLEAN NOT NULL DEFAULT FALSE,
    has_solutions BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(30) NOT NULL,
    visibility VARCHAR(20) NOT NULL,
    owner_id UUID NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_exams_owner_id ON exams (owner_id);
CREATE INDEX IF NOT EXISTS idx_exams_status ON exams (status);
CREATE INDEX IF NOT EXISTS idx_exams_subject_grade ON exams (subject, grade);
CREATE INDEX IF NOT EXISTS idx_exams_school_year ON exams (school_year);

CREATE TABLE IF NOT EXISTS exam_sections (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    exam_id UUID NOT NULL,
    order_index INTEGER NOT NULL,
    label VARCHAR(120),
    title VARCHAR(255),
    introduction JSONB,
    points NUMERIC(8, 2),
    source_meta JSONB
);

CREATE INDEX IF NOT EXISTS idx_exam_sections_exam_order ON exam_sections (exam_id, order_index);

CREATE TABLE IF NOT EXISTS exam_section_items (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    section_id UUID NOT NULL,
    order_index INTEGER NOT NULL,
    item_type VARCHAR(30) NOT NULL,
    question_id UUID,
    question_group_id UUID,
    display_number VARCHAR(30),
    display_label VARCHAR(120),
    points_override NUMERIC(8, 2)
);

CREATE INDEX IF NOT EXISTS idx_exam_section_items_section_order ON exam_section_items (section_id, order_index);
CREATE INDEX IF NOT EXISTS idx_exam_section_items_question_id ON exam_section_items (question_id);
CREATE INDEX IF NOT EXISTS idx_exam_section_items_group_id ON exam_section_items (question_group_id);

CREATE TABLE IF NOT EXISTS question_comments (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    question_id UUID NOT NULL,
    parent_id UUID,
    author_id UUID NOT NULL,
    author_role VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    attachments JSONB,
    is_official_answer BOOLEAN NOT NULL DEFAULT FALSE,
    is_resolved BOOLEAN NOT NULL DEFAULT FALSE,
    is_pinned BOOLEAN NOT NULL DEFAULT FALSE,
    reply_count INTEGER NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL,
    edited_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_qcomments_question_parent ON question_comments (question_id, parent_id, status);
CREATE INDEX IF NOT EXISTS idx_qcomments_author_id ON question_comments (author_id);
CREATE INDEX IF NOT EXISTS idx_qcomments_inbox ON question_comments (status, parent_id, is_resolved, created_at);

CREATE TABLE IF NOT EXISTS stored_files (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    original_filename VARCHAR(255) NOT NULL,
    stored_filename VARCHAR(255) NOT NULL,
    bucket VARCHAR(100) NOT NULL,
    object_key VARCHAR(500) NOT NULL,
    storage_provider VARCHAR(30) NOT NULL,
    content_type VARCHAR(150) NOT NULL,
    size_bytes BIGINT NOT NULL,
    checksum_sha256 VARCHAR(64),
    etag VARCHAR(128),
    category VARCHAR(40) NOT NULL,
    visibility VARCHAR(20) NOT NULL,
    status VARCHAR(30) NOT NULL,
    owner_id UUID NOT NULL,
    deleted_at TIMESTAMPTZ,
    CONSTRAINT uk_stored_files_bucket_object_key UNIQUE (bucket, object_key)
);

CREATE INDEX IF NOT EXISTS idx_stored_files_owner_id ON stored_files (owner_id);
CREATE INDEX IF NOT EXISTS idx_stored_files_category ON stored_files (category);
CREATE INDEX IF NOT EXISTS idx_stored_files_status ON stored_files (status);
CREATE INDEX IF NOT EXISTS idx_stored_files_status_created_at ON stored_files (status, created_at);

CREATE TABLE IF NOT EXISTS ocr_jobs (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    ai_job_id UUID,
    source_file_id UUID NOT NULL,
    source_filename VARCHAR(255),
    service_code VARCHAR(50) NOT NULL DEFAULT 'ocr',
    config_code VARCHAR(64),
    pipeline_type VARCHAR(64),
    model VARCHAR(128),
    status VARCHAR(30) NOT NULL,
    auto_import BOOLEAN NOT NULL DEFAULT FALSE,
    raw_output JSONB,
    schema_errors JSONB,
    usage_meta JSONB,
    input_tokens INTEGER NOT NULL DEFAULT 0,
    output_tokens INTEGER NOT NULL DEFAULT 0,
    cached_tokens INTEGER NOT NULL DEFAULT 0,
    credits NUMERIC(14, 6) NOT NULL DEFAULT 0,
    cost_usd NUMERIC(14, 6) NOT NULL DEFAULT 0,
    duration_ms INTEGER,
    error_message TEXT,
    imported_exam_id UUID,
    imported_at TIMESTAMPTZ,
    owner_id UUID NOT NULL,
    completed_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    deleted_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_ocr_jobs_ai_job_id ON ocr_jobs (ai_job_id);
CREATE INDEX IF NOT EXISTS idx_ocr_jobs_owner_id ON ocr_jobs (owner_id);
CREATE INDEX IF NOT EXISTS idx_ocr_jobs_status ON ocr_jobs (status);
CREATE INDEX IF NOT EXISTS idx_ocr_jobs_source_file_id ON ocr_jobs (source_file_id);
CREATE INDEX IF NOT EXISTS idx_ocr_jobs_imported_exam_id ON ocr_jobs (imported_exam_id);

CREATE TABLE IF NOT EXISTS outbox_events (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    updated_by UUID,
    aggregate_type VARCHAR(60) NOT NULL,
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(20) NOT NULL,
    retry_count INTEGER NOT NULL DEFAULT 0,
    max_retries INTEGER NOT NULL DEFAULT 5,
    next_retry_at TIMESTAMPTZ NOT NULL,
    locked_at TIMESTAMPTZ,
    processed_at TIMESTAMPTZ,
    last_error TEXT,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX IF NOT EXISTS idx_outbox_poll ON outbox_events (status, next_retry_at);
CREATE INDEX IF NOT EXISTS idx_outbox_aggregate ON outbox_events (aggregate_type, aggregate_id);
CREATE INDEX IF NOT EXISTS idx_outbox_processed_at ON outbox_events (status, processed_at);
