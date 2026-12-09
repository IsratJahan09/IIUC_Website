-- =====================================================================
-- V9 (Phases 4 and 11): notifications, notices, academic calendar,
-- support tickets, contact messages, system settings
-- =====================================================================
CREATE TABLE notifications (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    user_id     BIGINT        NOT NULL,
    title       VARCHAR(200)  NOT NULL,
    message     VARCHAR(500)  NULL,
    link        VARCHAR(255)  NULL,
    read_at     DATETIME      NULL,
    created_at  DATETIME      NOT NULL,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users (id)
);
CREATE INDEX idx_notif_user ON notifications (user_id, read_at, created_at);

CREATE TABLE notices (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    title       VARCHAR(200)   NOT NULL,
    body        VARCHAR(4000)  NOT NULL,
    category    VARCHAR(30)    NOT NULL,
    audience    VARCHAR(15)    NOT NULL,
    published   BOOLEAN        NOT NULL DEFAULT TRUE,
    posted_by   BIGINT         NOT NULL,
    created_at  DATETIME       NOT NULL,
    updated_at  DATETIME       NOT NULL,
    CONSTRAINT pk_notices PRIMARY KEY (id),
    CONSTRAINT ck_notice_audience CHECK (audience IN ('PUBLIC', 'ALL', 'STUDENT', 'INSTRUCTOR', 'STAFF'))
);
CREATE INDEX idx_notices_created ON notices (created_at);

CREATE TABLE calendar_events (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    title        VARCHAR(200)  NOT NULL,
    start_date   DATE          NOT NULL,
    end_date     DATE          NOT NULL,
    category     VARCHAR(30)   NOT NULL,
    description  VARCHAR(500)  NULL,
    created_at   DATETIME      NOT NULL,
    CONSTRAINT pk_calendar_events PRIMARY KEY (id)
);

CREATE TABLE support_tickets (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    ticket_no    VARCHAR(20)   NOT NULL,
    created_by   BIGINT        NOT NULL,
    category     VARCHAR(30)   NOT NULL,
    subject      VARCHAR(200)  NOT NULL,
    status       VARCHAR(15)   NOT NULL,
    assigned_to  BIGINT        NULL,
    created_at   DATETIME      NOT NULL,
    updated_at   DATETIME      NOT NULL,
    CONSTRAINT pk_support_tickets PRIMARY KEY (id),
    CONSTRAINT uk_ticket_no UNIQUE (ticket_no),
    CONSTRAINT fk_ticket_user FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_ticket_status CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED'))
);

CREATE TABLE ticket_messages (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    ticket_id   BIGINT         NOT NULL,
    author_id   BIGINT         NOT NULL,
    body        VARCHAR(4000)  NOT NULL,
    created_at  DATETIME       NOT NULL,
    CONSTRAINT pk_ticket_messages PRIMARY KEY (id),
    CONSTRAINT fk_tm_ticket FOREIGN KEY (ticket_id) REFERENCES support_tickets (id)
);

CREATE TABLE contact_messages (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    name        VARCHAR(120)   NOT NULL,
    email       VARCHAR(190)   NOT NULL,
    subject     VARCHAR(200)   NOT NULL,
    message     VARCHAR(4000)  NOT NULL,
    handled     BOOLEAN        NOT NULL DEFAULT FALSE,
    created_at  DATETIME       NOT NULL,
    CONSTRAINT pk_contact_messages PRIMARY KEY (id)
);

CREATE TABLE system_settings (
    setting_key    VARCHAR(60)   NOT NULL,
    setting_value  VARCHAR(255)  NOT NULL,
    description    VARCHAR(255)  NULL,
    CONSTRAINT pk_system_settings PRIMARY KEY (setting_key)
);

INSERT INTO system_settings (setting_key, setting_value, description) VALUES
 ('max_credits_per_semester', '21', 'Maximum credits a student may enroll in per semester'),
 ('min_credits_per_semester', '0', 'Minimum credits (informational)'),
 ('attendance_warning_percent', '75', 'Students below this attendance percentage get an alert'),
 ('attendance_edit_days', '7', 'Days after a class during which the instructor may edit attendance'),
 ('invoice_due_days', '30', 'Days after invoice generation until payment is due');
