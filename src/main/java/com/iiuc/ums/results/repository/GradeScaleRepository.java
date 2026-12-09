package com.iiuc.ums.results.repository;

import com.iiuc.ums.results.entity.GradeScale;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GradeScaleRepository extends JpaRepository<GradeScale, Long> {
    List<GradeScale> findAllByOrderByMinMarkDesc();
}
