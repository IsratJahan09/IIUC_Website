package com.iiuc.ums.attendance.repository;

import com.iiuc.ums.attendance.entity.AttendanceSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface AttendanceSessionRepository extends JpaRepository<AttendanceSession, Long> {
    List<AttendanceSession> findByOfferingIdOrderByClassDateDescSlotDesc(Long offeringId);
    boolean existsByOfferingIdAndClassDateAndSlot(Long offeringId, LocalDate classDate, int slot);
    long countByOfferingId(Long offeringId);
}
