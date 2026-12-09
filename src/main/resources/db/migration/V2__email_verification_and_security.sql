-- =====================================================================
-- V2 (Phase 3): email verification, one-time codes, login lockout
-- =====================================================================
ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN failed_attempts INT NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN locked_until DATETIME NULL;
ALTER TABLE users ADD COLUMN photo_path VARCHAR(255) NULL;

-- Accounts created before this phase are treated as verified.
UPDATE users SET email_verified = TRUE;

-- Email-verification links and password-reset OTPs. Only hashes are stored.
CREATE TABLE verification_tokens (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    user_id     BIGINT       NOT NULL,
    purpose     VARCHAR(20)  NOT NULL,
    token_hash  VARCHAR(64)  NOT NULL,
    expires_at  DATETIME     NOT NULL,
    attempts    INT          NOT NULL DEFAULT 0,
    used_at     DATETIME     NULL,
    created_at  DATETIME     NOT NULL,
    CONSTRAINT pk_verification_tokens PRIMARY KEY (id),
    CONSTRAINT fk_vt_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_vt_purpose CHECK (purpose IN ('EMAIL_VERIFY', 'PASSWORD_RESET'))
);
CREATE INDEX idx_vt_user_purpose ON verification_tokens (user_id, purpose, created_at);
CREATE INDEX idx_vt_hash ON verification_tokens (token_hash);
