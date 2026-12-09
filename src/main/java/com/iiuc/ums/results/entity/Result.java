package com.iiuc.ums.results.entity;

import com.iiuc.ums.enrollment.entity.Enrollment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Marks and grade of one enrollment.
 * Generated from tools/gen_entities.py to match the Flyway migration for table "results".
 */
@Entity
@Table(name = "results")
public class Result {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "enrollment_id")
    private Enrollment enrollment;

    @Column(name = "attendance_marks")
    private BigDecimal attendanceMarks;

    @Column(name = "class_test_marks")
    private BigDecimal classTestMarks;

    @Column(name = "mid_marks")
    private BigDecimal midMarks;

    @Column(name = "final_marks")
    private BigDecimal finalMarks;

    @Column(name = "total")
    private BigDecimal total;

    @Column(name = "letter")
    private String letter;

    @Column(name = "grade_point")
    private BigDecimal gradePoint;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status")
    private ResultStatus status;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public Result() {
    }

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Enrollment getEnrollment() {
        return enrollment;
    }

    public void setEnrollment(Enrollment enrollment) {
        this.enrollment = enrollment;
    }

    public BigDecimal getAttendanceMarks() {
        return attendanceMarks;
    }

    public void setAttendanceMarks(BigDecimal attendanceMarks) {
        this.attendanceMarks = attendanceMarks;
    }

    public BigDecimal getClassTestMarks() {
        return classTestMarks;
    }

    public void setClassTestMarks(BigDecimal classTestMarks) {
        this.classTestMarks = classTestMarks;
    }

    public BigDecimal getMidMarks() {
        return midMarks;
    }

    public void setMidMarks(BigDecimal midMarks) {
        this.midMarks = midMarks;
    }

    public BigDecimal getFinalMarks() {
        return finalMarks;
    }

    public void setFinalMarks(BigDecimal finalMarks) {
        this.finalMarks = finalMarks;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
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

    public ResultStatus getStatus() {
        return status;
    }

    public void setStatus(ResultStatus status) {
        this.status = status;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
