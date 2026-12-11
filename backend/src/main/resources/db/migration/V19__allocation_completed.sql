-- F7: a supervision can now be formally COMPLETED (final results released), which is different from
-- ENDED (replaced through an F8 supervisor change). V5 created the status CHECK without a name, so the
-- old constraint is found by its definition instead of by a guessed name.
DO $$
DECLARE
    c TEXT;
BEGIN
    FOR c IN
        SELECT conname
        FROM pg_constraint
        WHERE conrelid = 'allocation'::regclass
          AND contype = 'c'
          AND pg_get_constraintdef(oid) LIKE '%status%'
    LOOP
        EXECUTE format('ALTER TABLE allocation DROP CONSTRAINT %I', c);
    END LOOP;
END $$;

ALTER TABLE allocation
    ADD CONSTRAINT allocation_status_check CHECK (status IN ('ACTIVE', 'ENDED', 'COMPLETED'));

ALTER TABLE allocation ADD COLUMN completed_at TIMESTAMP;