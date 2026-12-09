package com.iiuc.ums.enrollment.repository;

import com.iiuc.ums.enrollment.entity.CourseOffering;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface CourseOfferingRepository extends JpaRepository<CourseOffering, Long> {

    List<CourseOffering> findBySemesterIdOrderByCourseCodeAscSectionAsc(Long semesterId);

    List<CourseOffering> findByInstructorIdOrderBySemesterStartDateDescCourseCodeAsc(Long instructorId);

    List<CourseOffering> findByInstructorIdAndSemesterId(Long instructorId, Long semesterId);

    boolean existsByCourseIdAndSemesterIdAndSectionIgnoreCase(Long courseId, Long semesterId, String section);

    /** Offerings of the given courses in a semester (used for "available courses" of a program). */
    List<CourseOffering> findBySemesterIdAndCourseIdInOrderByCourseCodeAscSectionAsc(Long semesterId, Collection<Long> courseIds);

    /** Row lock so two students cannot take the last seat at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from CourseOffering o where o.id = :id")
    Optional<CourseOffering> findForUpdate(@Param("id") Long id);
}
