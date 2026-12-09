package com.iiuc.ums.academics.repository;

import com.iiuc.ums.academics.entity.Program;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ProgramRepository extends JpaRepository<Program, Long> {
    boolean existsByCodeIgnoreCase(String code);
    List<Program> findAllByOrderByCodeAsc();
    long countByDepartmentId(Long departmentId);
}
