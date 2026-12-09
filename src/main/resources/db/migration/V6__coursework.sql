-- =====================================================================
-- V6 (Phase 8): course materials/announcements, assignments, submissions
-- =====================================================================
CREATE TABLE course_materials (
    id            BIGINT         NOT NULL AUTO_INCREMENT,
    offering_id   BIGINT         NOT NULL,
    kind          VARCHAR(15)    NOT NULL,
    title         VARCHAR(200)   NOT NULL,
    body          VARCHAR(4000)  NULL,
    file_path     VARCHAR(255)   NULL,
    file_name     VARCHAR(255)   NULL,
    content_type  VARCHAR(100)   NULL,
    posted_by     BIGINT         NOT NULL,
    created_at    DATETIME       NOT NULL,
    CONSTRAINT pk_course_materials PRIMARY KEY (id),
    CONSTRAINT fk_cm_offering FOREIGN KEY (offering_id) REFERENCES course_offerings (id),
    CONSTRAINT ck_cm_kind CHECK (kind IN ('MATERIAL', 'ANNOUNCEMENT'))
);
CREATE INDEX idx_cm_offering ON course_materials (offering_id, created_at);

CREATE TABLE assignments (
    id                  BIGINT         NOT NULL AUTO_INCREMENT,
    offering_id         BIGINT         NOT NULL,
    title               VARCHAR(200)   NOT NULL,
    description         VARCHAR(4000)  NULL,
    file_path           VARCHAR(255)   NULL,
    file_name           VARCHAR(255)   NULL,
    content_type        VARCHAR(100)   NULL,
    due_at              DATETIME       NOT NULL,
    max_marks           DECIMAL(6,2)   NOT NULL,
    allow_late          BOOLEAN        NOT NULL DEFAULT FALSE,
    allow_resubmission  BOOLEAN        NOT NULL DEFAULT FALSE,
    created_by          BIGINT         NOT NULL,
    created_at          DATETIME       NOT NULL,
    updated_at          DATETIME       NOT NULL,
    CONSTRAINT pk_assignments PRIMARY KEY (id),
    CONSTRAINT fk_asg_offering FOREIGN KEY (offering_id) REFERENCES course_offerings (id)
);
CREATE INDEX idx_asg_offering ON assignments (offering_id, due_at);

CREATE TABLE submissions (
    id             BIGINT         NOT NULL AUTO_INCREMENT,
    assignment_id  BIGINT         NOT NULL,
    student_id     BIGINT         NOT NULL,
    file_path      VARCHAR(255)   NOT NULL,
    file_name      VARCHAR(255)   NOT NULL,
    content_type   VARCHAR(100)   NOT NULL,
    note           VARCHAR(1000)  NULL,
    submitted_at   DATETIME       NOT NULL,
    late           BOOLEAN        NOT NULL DEFAULT FALSE,
    attempt        INT            NOT NULL DEFAULT 1,
    marks          DECIMAL(6,2)   NULL,
    feedback       VARCHAR(2000)  NULL,
    graded_at      DATETIME       NULL,
    graded_by      BIGINT         NULL,
    CONSTRAINT pk_submissions PRIMARY KEY (id),
    CONSTRAINT uk_submission UNIQUE (assignment_id, student_id),
    CONSTRAINT fk_sub_assignment FOREIGN KEY (assignment_id) REFERENCES assignments (id),
    CONSTRAINT fk_sub_student FOREIGN KEY (student_id) REFERENCES users (id)
);
