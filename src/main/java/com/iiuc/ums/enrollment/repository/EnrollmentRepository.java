package com.iiuc.ums.enrollment.repository;

import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.entity.EnrollmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface EnrollmentRepository extends JpaRepository<Enrollment, Long> {

    Optional<Enrollment> findByStudentIdAndOfferingId(Long studentId, Long offeringId);

    List<Enrollment> findByStudentIdAndStatusAndOfferingSemesterId(Long studentId, EnrollmentStatus status, Long semesterId);

    List<Enrollment> findByStudentIdAndStatusOrderByOfferingSemesterStartDateDesc(Long studentId, EnrollmentStatus status);

    List<Enrollment> findByOfferingIdAndStatusOrderByStudentStudentIdAsc(Long offeringId, EnrollmentStatus status);

    long countByOfferingIdAndStatus(Long offeringId, EnrollmentStatus status);

    boolean existsByStudentIdAndOfferingIdAndStatus(Long studentId, Long offeringId, EnrollmentStatus status);

    /** Same course already taken this semester in another section? */
    boolean existsByStudentIdAndStatusAndOfferingSemesterIdAndOfferingCourseId(Long studentId, EnrollmentStatus status,
                                                                                Long semesterId, Long courseId);

    @Query("select distinct e.student.id from Enrollment e where e.offering.semester.id = :semesterId and e.status = :status")
    List<Long> findStudentIdsBySemester(@Param("semesterId") Long semesterId, @Param("status") EnrollmentStatus status);

    @Query("select e.student.id from Enrollment e where e.offering.id = :offeringId and e.status = com.iiuc.ums.enrollment.entity.EnrollmentStatus.ENROLLED")
    List<Long> findActiveStudentIds(@Param("offeringId") Long offeringId);
}
