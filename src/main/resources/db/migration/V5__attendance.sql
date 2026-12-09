-- =====================================================================
-- V5 (Phase 7): attendance. One session per offering/date/slot; one record per student per session.
-- =====================================================================
CREATE TABLE attendance_sessions (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    offering_id  BIGINT        NOT NULL,
    class_date   DATE          NOT NULL,
    slot         INT           NOT NULL DEFAULT 1,
    topic        VARCHAR(200)  NULL,
    taken_by     BIGINT        NOT NULL,
    created_at   DATETIME      NOT NULL,
    updated_at   DATETIME      NOT NULL,
    CONSTRAINT pk_attendance_sessions PRIMARY KEY (id),
    CONSTRAINT uk_att_session UNIQUE (offering_id, class_date, slot),
    CONSTRAINT fk_att_offering FOREIGN KEY (offering_id) REFERENCES course_offerings (id)
);

CREATE TABLE attendance_records (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    session_id     BIGINT       NOT NULL,
    enrollment_id  BIGINT       NOT NULL,
    status         VARCHAR(10)  NOT NULL,
    CONSTRAINT pk_attendance_records PRIMARY KEY (id),
    CONSTRAINT uk_att_record UNIQUE (session_id, enrollment_id),
    CONSTRAINT fk_ar_session FOREIGN KEY (session_id) REFERENCES attendance_sessions (id),
    CONSTRAINT fk_ar_enrollment FOREIGN KEY (enrollment_id) REFERENCES enrollments (id),
    CONSTRAINT ck_ar_status CHECK (status IN ('PRESENT', 'ABSENT', 'LATE'))
);
CREATE INDEX idx_ar_enrollment ON attendance_records (enrollment_id);
