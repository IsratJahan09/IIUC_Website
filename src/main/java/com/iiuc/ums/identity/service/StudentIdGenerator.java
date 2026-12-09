package com.iiuc.ums.identity.service;

import com.iiuc.ums.identity.entity.StudentIdSequence;
import com.iiuc.ums.identity.repository.StudentIdSequenceRepository;
import com.iiuc.ums.shared.config.AppProperties;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Issues unique student IDs: prefix + 2-digit admission year + 5-digit number, e.g. S2600001.
 * <p>
 * Uniqueness is guaranteed twice: a row lock on the year's counter (no two transactions get the
 * same number) and the UNIQUE constraint on users.student_id (a last line of defence).
 */
@Service
public class StudentIdGenerator {

    private final StudentIdSequenceRepository repository;
    private final JdbcTemplate jdbcTemplate;
    private final AppProperties properties;
    private final Clock clock;

    public StudentIdGenerator(StudentIdSequenceRepository repository, JdbcTemplate jdbcTemplate,
                              AppProperties properties, Clock clock) {
        this.repository = repository;
        this.jdbcTemplate = jdbcTemplate;
        this.properties = properties;
        this.clock = clock;
    }

    /** Must run inside the transaction that saves the student, so a rollback also releases the number. */
    @Transactional(propagation = Propagation.MANDATORY)
    public String nextId() {
        int year = LocalDate.now(clock).getYear();
        ensureCounterExists(year);
        StudentIdSequence sequence = repository.findForUpdate(year)
                .orElseThrow(() -> new IllegalStateException("Student ID counter missing for " + year));
        int number = sequence.takeNext();
        return format(properties.studentId().prefix(), year, number);
    }

    static String format(String prefix, int year, int number) {
        return prefix + String.format("%02d%05d", year % 100, number);
    }

    /**
     * Creates the year's counter row the first time it is needed. If another transaction created it
     * at the same moment, the duplicate-key error is expected and ignored. Plain JDBC is used so the
     * expected error does not mark the surrounding JPA transaction as rollback-only.
     */
    private void ensureCounterExists(int year) {
        Integer existing = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM student_id_sequences WHERE admission_year = ?", Integer.class, year);
        if (existing != null && existing > 0) {
            return;
        }
        try {
            jdbcTemplate.update("INSERT INTO student_id_sequences (admission_year, next_value) VALUES (?, 1)", year);
        } catch (DataIntegrityViolationException alreadyCreated) {
            // created concurrently by another approval - fine
        }
    }
}
