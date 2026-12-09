package com.iiuc.ums.results.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * One row of the grading scale (minimum mark -> letter and grade point).
 * Generated from tools/gen_entities.py to match the Flyway migration for table "grade_scale".
 */
@Entity
@Table(name = "grade_scale")
public class GradeScale {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "min_mark")
    private BigDecimal minMark;

    @Column(name = "letter")
    private String letter;

    @Column(name = "grade_point")
    private BigDecimal gradePoint;

    public GradeScale() {
    }

    public Long getId() {
        return id;
    }

    public BigDecimal getMinMark() {
        return minMark;
    }

    public void setMinMark(BigDecimal minMark) {
        this.minMark = minMark;
    }

    public String getLetter() {
        return letter;
    }

    public void setLetter(String letter) {
        this.letter = letter;
    }

    public BigDecimal getGradePoint() {
        return gradePoint;
    }

    public void setGradePoint(BigDecimal gradePoint) {
        this.gradePoint = gradePoint;
    }
}
