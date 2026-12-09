package com.iiuc.ums.results.repository;

import com.iiuc.ums.results.entity.Result;
import com.iiuc.ums.results.entity.ResultStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ResultRepository extends JpaRepository<Result, Long> {
    Optional<Result> findByEnrollmentId(Long enrollmentId);
    List<Result> findByEnrollmentOfferingId(Long offeringId);
    List<Result> findByEnrollmentStudentIdAndStatus(Long studentId, ResultStatus status);
    List<Result> findByEnrollmentOfferingSemesterIdAndStatus(Long semesterId, ResultStatus status);

    /** Has the student passed (published, grade point above 0) the given course in any semester? */
    @Query("""
            select count(r) > 0 from Result r
            where r.enrollment.student.id = :studentId and r.enrollment.offering.course.id = :courseId
              and r.status = com.iiuc.ums.results.entity.ResultStatus.PUBLISHED and r.gradePoint > 0
            """)
    boolean hasPassed(@Param("studentId") Long studentId, @Param("courseId") Long courseId);
}
