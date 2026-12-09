-- =====================================================================
-- V8 (Phase 10): fee structure, waivers, invoices, manual payments
-- Money is DECIMAL(12,2), never floating point.
-- =====================================================================
CREATE TABLE fee_structures (
    id          BIGINT         NOT NULL AUTO_INCREMENT,
    program_id  BIGINT         NOT NULL,
    fee_type    VARCHAR(20)    NOT NULL,
    label       VARCHAR(100)   NOT NULL,
    amount      DECIMAL(12,2)  NOT NULL,
    active      BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at  DATETIME       NOT NULL,
    updated_at  DATETIME       NOT NULL,
    CONSTRAINT pk_fee_structures PRIMARY KEY (id),
    CONSTRAINT uk_fee_structure UNIQUE (program_id, fee_type, label),
    CONSTRAINT fk_fee_program FOREIGN KEY (program_id) REFERENCES programs (id),
    CONSTRAINT ck_fee_type CHECK (fee_type IN ('TUITION_PER_CREDIT', 'ADMISSION', 'LAB_PER_COURSE', 'SEMESTER_FEE', 'OTHER'))
);

CREATE TABLE waivers (
    id           BIGINT         NOT NULL AUTO_INCREMENT,
    student_id   BIGINT         NOT NULL,
    semester_id  BIGINT         NOT NULL,
    waiver_type  VARCHAR(20)    NOT NULL,
    percent      DECIMAL(5,2)   NOT NULL,
    reason       VARCHAR(255)   NULL,
    approved_by  BIGINT         NOT NULL,
    created_at   DATETIME       NOT NULL,
    CONSTRAINT pk_waivers PRIMARY KEY (id),
    CONSTRAINT uk_waiver UNIQUE (student_id, semester_id),
    CONSTRAINT fk_waiver_student FOREIGN KEY (student_id) REFERENCES users (id),
    CONSTRAINT fk_waiver_semester FOREIGN KEY (semester_id) REFERENCES semesters (id)
);

CREATE TABLE invoices (
    id           BIGINT         NOT NULL AUTO_INCREMENT,
    invoice_no   VARCHAR(30)    NOT NULL,
    student_id   BIGINT         NOT NULL,
    semester_id  BIGINT         NOT NULL,
    gross        DECIMAL(12,2)  NOT NULL,
    discount     DECIMAL(12,2)  NOT NULL,
    payable      DECIMAL(12,2)  NOT NULL,
    paid         DECIMAL(12,2)  NOT NULL,
    due_date     DATE           NOT NULL,
    status       VARCHAR(12)    NOT NULL,
    created_at   DATETIME       NOT NULL,
    updated_at   DATETIME       NOT NULL,
    version      BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT pk_invoices PRIMARY KEY (id),
    CONSTRAINT uk_invoice_no UNIQUE (invoice_no),
    CONSTRAINT uk_invoice_student_semester UNIQUE (student_id, semester_id),
    CONSTRAINT fk_inv_student FOREIGN KEY (student_id) REFERENCES users (id),
    CONSTRAINT fk_inv_semester FOREIGN KEY (semester_id) REFERENCES semesters (id),
    CONSTRAINT ck_inv_status CHECK (status IN ('UNPAID', 'PARTIAL', 'PAID'))
);

CREATE TABLE invoice_lines (
    id           BIGINT         NOT NULL AUTO_INCREMENT,
    invoice_id   BIGINT         NOT NULL,
    description  VARCHAR(200)   NOT NULL,
    amount       DECIMAL(12,2)  NOT NULL,
    CONSTRAINT pk_invoice_lines PRIMARY KEY (id),
    CONSTRAINT fk_il_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id)
);

CREATE TABLE payments (
    id                BIGINT         NOT NULL AUTO_INCREMENT,
    receipt_no        VARCHAR(30)    NULL,
    invoice_id        BIGINT         NOT NULL,
    student_id        BIGINT         NOT NULL,
    amount            DECIMAL(12,2)  NOT NULL,
    method            VARCHAR(15)    NOT NULL,
    transaction_ref   VARCHAR(60)    NOT NULL,
    status            VARCHAR(25)    NOT NULL,
    submitted_at      DATETIME       NOT NULL,
    verified_by       BIGINT         NULL,
    verified_at       DATETIME       NULL,
    rejection_reason  VARCHAR(255)   NULL,
    CONSTRAINT pk_payments PRIMARY KEY (id),
    CONSTRAINT uk_payment_receipt UNIQUE (receipt_no),
    CONSTRAINT uk_payment_reference UNIQUE (method, transaction_ref),
    CONSTRAINT fk_pay_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id),
    CONSTRAINT fk_pay_student FOREIGN KEY (student_id) REFERENCES users (id),
    CONSTRAINT ck_pay_method CHECK (method IN ('BKASH', 'NAGAD', 'ROCKET', 'BANK', 'CASH')),
    CONSTRAINT ck_pay_status CHECK (status IN ('PENDING_VERIFICATION', 'VERIFIED', 'REJECTED'))
);
CREATE INDEX idx_pay_status ON payments (status);
