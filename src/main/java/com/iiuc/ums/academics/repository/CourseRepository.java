package com.iiuc.ums.academics.repository;

import com.iiuc.ums.academics.entity.Course;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface CourseRepository extends JpaRepository<Course, Long> {
    boolean existsByCodeIgnoreCase(String code);
    List<Course> findAllByActiveTrueOrderByCodeAsc();
    long countByActiveTrue();

    @Query("""
            select c from Course c
            where (:departmentId is null or c.department.id = :departmentId)
              and (:q is null or lower(c.code) like :q or lower(c.title) like :q)
            """)
    Page<Course> search(@Param("departmentId") Long departmentId, @Param("q") String q, Pageable pageable);
}
