-- =====================================================================
-- V7 (Phase 9): grade scale and course results
-- =====================================================================
CREATE TABLE grade_scale (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    min_mark     DECIMAL(5,2)  NOT NULL,
    letter       VARCHAR(3)    NOT NULL,
    grade_point  DECIMAL(3,2)  NOT NULL,
    CONSTRAINT pk_grade_scale PRIMARY KEY (id),
    CONSTRAINT uk_grade_scale_min UNIQUE (min_mark)
);

-- UGC (Bangladesh) uniform grading system. Admins can change it later.
INSERT INTO grade_scale (min_mark, letter, grade_point) VALUES
 (80, 'A+', 4.00), (75, 'A', 3.75), (70, 'A-', 3.50), (65, 'B+', 3.25), (60, 'B', 3.00),
 (55, 'B-', 2.75), (50, 'C+', 2.50), (45, 'C', 2.25), (40, 'D', 2.00), (0, 'F', 0.00);

-- Marks: attendance (10) + class tests/assignments (20) + mid-term (30) + final (40) = 100
CREATE TABLE results (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    enrollment_id     BIGINT        NOT NULL,
    attendance_marks  DECIMAL(5,2)  NULL,
    class_test_marks  DECIMAL(5,2)  NULL,
    mid_marks         DECIMAL(5,2)  NULL,
    final_marks       DECIMAL(5,2)  NULL,
    total             DECIMAL(5,2)  NULL,
    letter            VARCHAR(3)    NULL,
    grade_point       DECIMAL(3,2)  NULL,
    status            VARCHAR(12)   NOT NULL,
    published_at      DATETIME      NULL,
    created_at        DATETIME      NOT NULL,
    updated_at        DATETIME      NOT NULL,
    CONSTRAINT pk_results PRIMARY KEY (id),
    CONSTRAINT uk_results_enrollment UNIQUE (enrollment_id),
    CONSTRAINT fk_res_enrollment FOREIGN KEY (enrollment_id) REFERENCES enrollments (id),
    CONSTRAINT ck_res_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'PUBLISHED'))
);
