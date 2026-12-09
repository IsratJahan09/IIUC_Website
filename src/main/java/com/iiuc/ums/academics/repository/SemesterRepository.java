package com.iiuc.ums.academics.repository;

import com.iiuc.ums.academics.entity.Semester;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface SemesterRepository extends JpaRepository<Semester, Long> {
    boolean existsByNameIgnoreCase(String name);
    Optional<Semester> findFirstByCurrentTrue();
    List<Semester> findAllByOrderByStartDateDesc();

    @Modifying
    @Query("update Semester s set s.current = false where s.current = true")
    int clearCurrent();
}
