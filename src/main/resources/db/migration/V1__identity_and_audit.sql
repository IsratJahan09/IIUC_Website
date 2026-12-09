-- =====================================================================
-- V1 (Phase 2): user accounts, student ID sequence, remember-me tokens,
-- and the audit log for administrative actions.
-- =====================================================================

-- One row per person who can sign in. Exactly one role per user.
CREATE TABLE users (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    full_name         VARCHAR(120)  NOT NULL,
    email             VARCHAR(190)  NOT NULL,
    password_hash     VARCHAR(100)  NOT NULL,
    phone             VARCHAR(20)   NULL,
    role              VARCHAR(20)   NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    student_id        VARCHAR(20)   NULL,      -- students only, set on approval / creation
    employee_id       VARCHAR(30)   NULL,      -- instructors and staff (as given at registration)
    designation       VARCHAR(80)   NULL,      -- instructors and staff
    status_reason     VARCHAR(255)  NULL,      -- why rejected / deactivated
    status_changed_by BIGINT        NULL,
    status_changed_at DATETIME      NULL,
    last_login_at     DATETIME      NULL,
    created_at        DATETIME      NOT NULL,
    updated_at        DATETIME      NOT NULL,
    version           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_student_id UNIQUE (student_id),
    CONSTRAINT uk_users_employee_id UNIQUE (employee_id),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'STUDENT', 'INSTRUCTOR', 'STAFF')),
    CONSTRAINT ck_users_status CHECK (status IN ('PENDING_APPROVAL', 'ACTIVE', 'DEACTIVATED', 'REJECTED'))
);

CREATE INDEX idx_users_role_status ON users (role, status);
CREATE INDEX idx_users_created_at ON users (created_at);

-- Gap-free, concurrency-safe counter per admission year for student IDs.
CREATE TABLE student_id_sequences (
    admission_year INT    NOT NULL,
    next_value     INT    NOT NULL,
    CONSTRAINT pk_student_id_sequences PRIMARY KEY (admission_year)
);

-- Spring Security persistent remember-me tokens (revocable, unlike cookie-only tokens).
CREATE TABLE persistent_logins (
    username  VARCHAR(190) NOT NULL,
    series    VARCHAR(64)  NOT NULL,
    token     VARCHAR(64)  NOT NULL,
    last_used TIMESTAMP    NOT NULL,
    CONSTRAINT pk_persistent_logins PRIMARY KEY (series)
);

CREATE INDEX idx_persistent_logins_username ON persistent_logins (username);

-- Who did what, when. Written by AuditService; never updated or deleted by the app.
CREATE TABLE audit_log (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    actor_id     BIGINT        NULL,          -- null for system actions
    actor_email  VARCHAR(190)  NULL,
    action       VARCHAR(60)   NOT NULL,
    target_type  VARCHAR(60)   NULL,
    target_id    BIGINT        NULL,
    details      VARCHAR(500)  NULL,
    ip_address   VARCHAR(45)   NULL,
    created_at   DATETIME      NOT NULL,
    CONSTRAINT pk_audit_log PRIMARY KEY (id)
);

CREATE INDEX idx_audit_log_created_at ON audit_log (created_at);
CREATE INDEX idx_audit_log_target ON audit_log (target_type, target_id);
