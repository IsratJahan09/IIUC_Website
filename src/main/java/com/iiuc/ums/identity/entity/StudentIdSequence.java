package com.iiuc.ums.identity.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Next free student number for one admission year. Read with a row lock so two
 * approvals at the same moment can never receive the same number.
 */
@Entity
@Table(name = "student_id_sequences")
public class StudentIdSequence {

    @Id
    @Column(name = "admission_year")
    private Integer admissionYear;

    @Column(name = "next_value", nullable = false)
    private int nextValue;

    protected StudentIdSequence() {
        // for JPA
    }

    public StudentIdSequence(int admissionYear) {
        this.admissionYear = admissionYear;
        this.nextValue = 1;
    }

    /** Returns the current value and advances the counter. */
    public int takeNext() {
        return nextValue++;
    }

    public Integer getAdmissionYear() {
        return admissionYear;
    }

    public int getNextValue() {
        return nextValue;
    }
}
