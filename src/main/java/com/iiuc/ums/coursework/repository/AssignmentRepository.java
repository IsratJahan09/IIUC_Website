package com.iiuc.ums.coursework.repository;

import com.iiuc.ums.coursework.entity.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findByOfferingIdOrderByDueAtDesc(Long offeringId);
    List<Assignment> findByOfferingIdInOrderByDueAtAsc(Collection<Long> offeringIds);
}
