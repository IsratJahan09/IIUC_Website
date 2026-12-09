-- =====================================================================
-- V3 (Phases 4-6): departments, programs, semesters, courses, student profiles
-- =====================================================================
CREATE TABLE departments (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    code        VARCHAR(20)   NOT NULL,
    name        VARCHAR(120)  NOT NULL,
    faculty     VARCHAR(120)  NULL,
    created_at  DATETIME      NOT NULL,
    updated_at  DATETIME      NOT NULL,
    CONSTRAINT pk_departments PRIMARY KEY (id),
    CONSTRAINT uk_departments_code UNIQUE (code)
);

CREATE TABLE programs (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    code               VARCHAR(20)   NOT NULL,
    name               VARCHAR(150)  NOT NULL,
    department_id      BIGINT        NOT NULL,
    level              VARCHAR(20)   NOT NULL,
    total_credits      DECIMAL(5,1)  NOT NULL,
    duration_semesters INT           NOT NULL,
    created_at         DATETIME      NOT NULL,
    updated_at         DATETIME      NOT NULL,
    CONSTRAINT pk_programs PRIMARY KEY (id),
    CONSTRAINT uk_programs_code UNIQUE (code),
    CONSTRAINT fk_programs_department FOREIGN KEY (department_id) REFERENCES departments (id),
    CONSTRAINT ck_programs_level CHECK (level IN ('UNDERGRADUATE', 'POSTGRADUATE'))
);

CREATE TABLE semesters (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    name              VARCHAR(40)  NOT NULL,
    start_date        DATE         NOT NULL,
    end_date          DATE         NOT NULL,
    enrollment_start  DATE         NOT NULL,
    enrollment_end    DATE         NOT NULL,
    add_drop_end      DATE         NOT NULL,
    current_semester  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at        DATETIME     NOT NULL,
    updated_at        DATETIME     NOT NULL,
    CONSTRAINT pk_semesters PRIMARY KEY (id),
    CONSTRAINT uk_semesters_name UNIQUE (name)
);

CREATE TABLE courses (
    id             BIGINT         NOT NULL AUTO_INCREMENT,
    code           VARCHAR(20)    NOT NULL,
    title          VARCHAR(150)   NOT NULL,
    credits        DECIMAL(3,1)   NOT NULL,
    course_type    VARCHAR(10)    NOT NULL,
    department_id  BIGINT         NOT NULL,
    description    VARCHAR(1000)  NULL,
    active         BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at     DATETIME       NOT NULL,
    updated_at     DATETIME       NOT NULL,
    CONSTRAINT pk_courses PRIMARY KEY (id),
    CONSTRAINT uk_courses_code UNIQUE (code),
    CONSTRAINT fk_courses_department FOREIGN KEY (department_id) REFERENCES departments (id),
    CONSTRAINT ck_courses_type CHECK (course_type IN ('THEORY', 'LAB'))
);

CREATE TABLE course_prerequisites (
    id               BIGINT NOT NULL AUTO_INCREMENT,
    course_id        BIGINT NOT NULL,
    prerequisite_id  BIGINT NOT NULL,
    CONSTRAINT pk_course_prerequisites PRIMARY KEY (id),
    CONSTRAINT uk_course_prereq UNIQUE (course_id, prerequisite_id),
    CONSTRAINT fk_prereq_course FOREIGN KEY (course_id) REFERENCES courses (id),
    CONSTRAINT fk_prereq_required FOREIGN KEY (prerequisite_id) REFERENCES courses (id)
);

-- Which courses belong to which program, and in which level/semester of the curriculum.
CREATE TABLE program_courses (
    id              BIGINT NOT NULL AUTO_INCREMENT,
    program_id      BIGINT NOT NULL,
    course_id       BIGINT NOT NULL,
    level_semester  INT    NOT NULL,
    CONSTRAINT pk_program_courses PRIMARY KEY (id),
    CONSTRAINT uk_program_courses UNIQUE (program_id, course_id),
    CONSTRAINT fk_pc_program FOREIGN KEY (program_id) REFERENCES programs (id),
    CONSTRAINT fk_pc_course FOREIGN KEY (course_id) REFERENCES courses (id)
);

ALTER TABLE users ADD COLUMN department_id BIGINT NULL;
ALTER TABLE users ADD CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments (id);

CREATE TABLE student_profiles (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    user_id            BIGINT        NOT NULL,
    program_id         BIGINT        NULL,
    date_of_birth      DATE          NULL,
    gender             VARCHAR(10)   NULL,
    address            VARCHAR(255)  NULL,
    guardian_name      VARCHAR(120)  NULL,
    guardian_relation  VARCHAR(40)   NULL,
    guardian_phone     VARCHAR(20)   NULL,
    admission_date     DATE          NULL,
    created_at         DATETIME      NOT NULL,
    updated_at         DATETIME      NOT NULL,
    CONSTRAINT pk_student_profiles PRIMARY KEY (id),
    CONSTRAINT uk_student_profiles_user UNIQUE (user_id),
    CONSTRAINT fk_sp_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_sp_program FOREIGN KEY (program_id) REFERENCES programs (id)
);
