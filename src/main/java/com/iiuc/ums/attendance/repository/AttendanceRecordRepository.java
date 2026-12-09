package com.iiuc.ums.attendance.repository;

import com.iiuc.ums.attendance.entity.AttendanceRecord;
import com.iiuc.ums.attendance.entity.AttendanceStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AttendanceRecordRepository extends JpaRepository<AttendanceRecord, Long> {
    List<AttendanceRecord> findBySessionId(Long sessionId);
    Optional<AttendanceRecord> findBySessionIdAndEnrollmentId(Long sessionId, Long enrollmentId);
    List<AttendanceRecord> findByEnrollmentIdOrderBySessionClassDateDesc(Long enrollmentId);
    long countByEnrollmentId(Long enrollmentId);
    long countByEnrollmentIdAndStatus(Long enrollmentId, AttendanceStatus status);
}
