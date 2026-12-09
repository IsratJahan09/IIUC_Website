package com.iiuc.ums.finance.repository;

import com.iiuc.ums.finance.entity.Waiver;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WaiverRepository extends JpaRepository<Waiver, Long> {
    Optional<Waiver> findByStudentIdAndSemesterId(Long studentId, Long semesterId);
    List<Waiver> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    List<Waiver> findAllByOrderByCreatedAtDesc();
}
