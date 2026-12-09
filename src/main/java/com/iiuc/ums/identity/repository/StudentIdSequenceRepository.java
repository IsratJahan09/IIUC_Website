package com.iiuc.ums.identity.repository;

import com.iiuc.ums.identity.entity.StudentIdSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StudentIdSequenceRepository extends JpaRepository<StudentIdSequence, Integer> {

    /** SELECT ... FOR UPDATE: other transactions wait until this one commits. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StudentIdSequence s where s.admissionYear = :year")
    Optional<StudentIdSequence> findForUpdate(@Param("year") Integer year);
}
