-- Hardening indexes, enum check cleanup, difficulty_level backfill, and soft-delete support for users & topics.

-- 1. Drop legacy Hibernate-generated enum CHECK constraints so enum evolution never fails.
ALTER TABLE IF EXISTS stored_files DROP CONSTRAINT IF EXISTS stored_files_category_check;
ALTER TABLE IF EXISTS questions DROP CONSTRAINT IF EXISTS questions_difficulty_check;
ALTER TABLE IF EXISTS users DROP CONSTRAINT IF EXISTS users_status_check;

-- 2. Ensure difficulty_level is backfilled for any legacy rows.
UPDATE questions
SET difficulty_level = CASE difficulty
    WHEN 'RECOGNITION' THEN 1
    WHEN 'COMPREHENSION' THEN 2
    WHEN 'APPLICATION' THEN 3
    WHEN 'HIGH_APPLICATION' THEN 4
    ELSE NULL
END
WHERE difficulty IS NOT NULL
  AND difficulty_level IS NULL;

-- 3. Add soft-delete column for users.
ALTER TABLE users ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

-- 4. Drop legacy hard UNIQUE constraints on users(username, email, phone_number) and topics(code)
--    regardless of Hibernate-generated constraint names, then replace with partial unique indexes.
DO $$
DECLARE
    rec RECORD;
BEGIN
    FOR rec IN
        SELECT c.conrelid::regclass AS table_name, c.conname
        FROM pg_constraint c
        JOIN pg_class t ON t.oid = c.conrelid
        JOIN pg_namespace n ON n.oid = t.relnamespace
        JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = ANY (c.conkey)
        WHERE n.nspname = current_schema()
          AND c.contype = 'u'
          AND array_length(c.conkey, 1) = 1
          AND (
              (t.relname = 'users' AND a.attname IN ('username', 'email', 'phone_number'))
              OR (t.relname = 'topics' AND a.attname = 'code')
          )
    LOOP
        EXECUTE format('ALTER TABLE %s DROP CONSTRAINT IF EXISTS %I', rec.table_name, rec.conname);
    END LOOP;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_users_username_active
    ON users (LOWER(username))
    WHERE status <> 'DELETED';

CREATE UNIQUE INDEX IF NOT EXISTS uk_users_email_active
    ON users (LOWER(email))
    WHERE status <> 'DELETED';

CREATE UNIQUE INDEX IF NOT EXISTS uk_users_phone_active
    ON users (phone_number)
    WHERE phone_number IS NOT NULL AND status <> 'DELETED';

CREATE UNIQUE INDEX IF NOT EXISTS uk_topics_code_active
    ON topics (UPPER(code))
    WHERE status <> 'DELETED';

-- 5. Add index supporting OutboxRelayService.recoverStaleLocks().
CREATE INDEX IF NOT EXISTS idx_outbox_stale_lock
    ON outbox_events (status, locked_at);
