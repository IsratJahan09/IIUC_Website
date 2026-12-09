-- =====================================================================
-- V4 (Phases 6-7): course offerings (sections), class schedules, enrollments
-- =====================================================================
CREATE TABLE course_offerings (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    course_id      BIGINT       NOT NULL,
    semester_id    BIGINT       NOT NULL,
    section        VARCHAR(10)  NOT NULL,
    instructor_id  BIGINT       NULL,
    capacity       INT          NOT NULL,
    room           VARCHAR(40)  NULL,
    status         VARCHAR(10)  NOT NULL,
    results_status VARCHAR(12)  NOT NULL DEFAULT 'OPEN',
    created_at     DATETIME     NOT NULL,
    updated_at     DATETIME     NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_course_offerings PRIMARY KEY (id),
    CONSTRAINT uk_offering UNIQUE (course_id, semester_id, section),
    CONSTRAINT fk_off_course FOREIGN KEY (course_id) REFERENCES courses (id),
    CONSTRAINT fk_off_semester FOREIGN KEY (semester_id) REFERENCES semesters (id),
    CONSTRAINT fk_off_instructor FOREIGN KEY (instructor_id) REFERENCES users (id),
    CONSTRAINT ck_off_status CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT ck_off_results CHECK (results_status IN ('OPEN', 'SUBMITTED', 'PUBLISHED'))
);
CREATE INDEX idx_off_semester ON course_offerings (semester_id);
CREATE INDEX idx_off_instructor ON course_offerings (instructor_id);

CREATE TABLE class_schedules (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    offering_id  BIGINT       NOT NULL,
    day_of_week  VARCHAR(10)  NOT NULL,
    start_time   TIME         NOT NULL,
    end_time     TIME         NOT NULL,
    room         VARCHAR(40)  NOT NULL,
    created_at   DATETIME     NOT NULL,
    CONSTRAINT pk_class_schedules PRIMARY KEY (id),
    CONSTRAINT fk_cs_offering FOREIGN KEY (offering_id) REFERENCES course_offerings (id)
);
CREATE INDEX idx_cs_day_room ON class_schedules (day_of_week, room);

CREATE TABLE enrollments (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    student_id   BIGINT       NOT NULL,
    offering_id  BIGINT       NOT NULL,
    status       VARCHAR(10)  NOT NULL,
    enrolled_at  DATETIME     NOT NULL,
    dropped_at   DATETIME     NULL,
    CONSTRAINT pk_enrollments PRIMARY KEY (id),
    CONSTRAINT uk_enrollment UNIQUE (student_id, offering_id),
    CONSTRAINT fk_enr_student FOREIGN KEY (student_id) REFERENCES users (id),
    CONSTRAINT fk_enr_offering FOREIGN KEY (offering_id) REFERENCES course_offerings (id),
    CONSTRAINT ck_enr_status CHECK (status IN ('ENROLLED', 'DROPPED'))
);
CREATE INDEX idx_enr_offering ON enrollments (offering_id, status);
