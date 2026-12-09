package com.iiuc.ums.coursework.repository;

import com.iiuc.ums.coursework.entity.Submission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {
    Optional<Submission> findByAssignmentIdAndStudentId(Long assignmentId, Long studentId);
    List<Submission> findByAssignmentIdOrderByStudentStudentIdAsc(Long assignmentId);
    List<Submission> findByStudentId(Long studentId);
    long countByAssignmentId(Long assignmentId);
}
