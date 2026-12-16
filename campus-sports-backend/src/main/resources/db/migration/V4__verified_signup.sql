ALTER TABLE sys_user
    MODIFY username VARCHAR(64) NULL,
    MODIFY real_name VARCHAR(64) NULL,
    ADD COLUMN contact VARCHAR(254) UNIQUE,
    ADD COLUMN college VARCHAR(80),
    ADD COLUMN grade VARCHAR(20),
    ADD COLUMN profile_completed_at DATETIME,
    ADD CONSTRAINT chk_registration_profile CHECK (
        contact IS NULL OR
        (status='INCOMPLETE' AND profile_completed_at IS NULL AND username IS NULL) OR
        (status<>'INCOMPLETE' AND profile_completed_at IS NOT NULL AND username IS NOT NULL
            AND real_name IS NOT NULL AND student_no IS NOT NULL AND college IS NOT NULL AND grade IS NOT NULL)
    );

-- Existing accounts keep their identifiers and access, without fabricated college or grade values.
UPDATE sys_user SET profile_completed_at=created_at WHERE contact IS NULL;
