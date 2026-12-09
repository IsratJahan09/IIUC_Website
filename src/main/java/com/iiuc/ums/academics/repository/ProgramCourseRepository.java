package com.iiuc.ums.academics.repository;

import com.iiuc.ums.academics.entity.ProgramCourse;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProgramCourseRepository extends JpaRepository<ProgramCourse, Long> {
    List<ProgramCourse> findByProgramIdOrderByLevelSemesterAscCourseCodeAsc(Long programId);
    List<ProgramCourse> findByCourseId(Long courseId);
    boolean existsByProgramIdAndCourseId(Long programId, Long courseId);
}
