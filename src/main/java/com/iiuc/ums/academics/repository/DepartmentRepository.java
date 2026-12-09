package com.iiuc.ums.academics.repository;

import com.iiuc.ums.academics.entity.Department;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DepartmentRepository extends JpaRepository<Department, Long> {
    boolean existsByCodeIgnoreCase(String code);
    List<Department> findAllByOrderByCodeAsc();
}
