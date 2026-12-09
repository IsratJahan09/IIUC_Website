package com.iiuc.ums.attendance.service;

import com.iiuc.ums.attendance.entity.AttendanceRecord;
import com.iiuc.ums.attendance.entity.AttendanceSession;
import com.iiuc.ums.attendance.entity.AttendanceStatus;
import com.iiuc.ums.attendance.repository.AttendanceRecordRepository;
import com.iiuc.ums.attendance.repository.AttendanceSessionRepository;
import com.iiuc.ums.communication.service.NotificationService;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.service.CourseAccess;
import com.iiuc.ums.enrollment.service.EnrollmentService;
import com.iiuc.ums.settings.service.SettingsService;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Attendance. Only the course's own instructor can take or edit it, and only for dates inside the
 * semester, not in the future and within the edit window (setting "attendance_edit_days").
 * Students can only read their own records. LATE counts as present for the percentage.
 */
@Service
@Transactional(readOnly = true)
public class AttendanceService {

    /** Attendance summary of one enrollment. */
    public record Summary(Enrollment enrollment, long classes, long present, long late, long absent) {
        public BigDecimal percent() {
            return classes == 0 ? BigDecimal.valueOf(100)
                    : BigDecimal.valueOf((present + late) * 100.0 / classes).setScale(1, RoundingMode.HALF_UP);
        }
    }

    private final AttendanceSessionRepository sessions;
    private final AttendanceRecordRepository records;
    private final EnrollmentService enrollmentService;
    private final CourseAccess access;
    private final SettingsService settings;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public AttendanceService(AttendanceSessionRepository sessions, AttendanceRecordRepository records,
                             EnrollmentService enrollmentService, CourseAccess access, SettingsService settings,
                             NotificationService notifications, AuditService audit, Clock clock) {
        this.sessions = sessions;
        this.records = records;
        this.enrollmentService = enrollmentService;
        this.access = access;
        this.settings = settings;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    public List<AttendanceSession> sessionsOf(Long offeringId) {
        return sessions.findByOfferingIdOrderByClassDateDescSlotDesc(offeringId);
    }

    public AttendanceSession session(Long sessionId, Long instructorId) {
        AttendanceSession s = sessions.findById(sessionId).orElseThrow(() -> new ResourceNotFoundException("Not found"));
        access.requireInstructorOf(s.getOffering().getId(), instructorId);
        return s;
    }

    /** enrollmentId -> status for a session (for pre-filling the edit form). */
    public Map<Long, AttendanceStatus> marksOf(Long sessionId) {
        Map<Long, AttendanceStatus> map = new HashMap<>();
        for (AttendanceRecord r : records.findBySessionId(sessionId)) {
            map.put(r.getEnrollment().getId(), r.getStatus());
        }
        return map;
    }

    /**
     * Creates the session (or updates it when {@code sessionId} is given) and stores one record per
     * enrolled student. {@code marks} maps enrollmentId -> status; missing students are marked ABSENT.
     */
    @Transactional
    public AttendanceSession save(Long instructorId, Long offeringId, Long sessionId, LocalDate date, int slot,
                                  String topic, Map<Long, AttendanceStatus> marks) {
        CourseOffering offering = access.requireInstructorOf(offeringId, instructorId);
        AttendanceSession session;
        if (sessionId == null) {
            validateDate(offering, date);
            if (slot < 1 || slot > 4) {
                throw new BusinessException("Class slot must be 1-4.");
            }
            if (sessions.existsByOfferingIdAndClassDateAndSlot(offeringId, date, slot)) {
                throw new BusinessException("Attendance for " + date + " (class " + slot + ") already exists. Edit it instead.");
            }
            session = new AttendanceSession();
            session.setOffering(offering);
            session.setClassDate(date);
            session.setSlot(slot);
            session.setTakenBy(instructorId);
        } else {
            session = sessions.findById(sessionId).filter(s -> s.getOffering().getId().equals(offeringId))
                    .orElseThrow(() -> new ResourceNotFoundException("Not found"));
            int editDays = settings.getInt(SettingsService.ATTENDANCE_EDIT_DAYS);
            if (session.getClassDate().plusDays(editDays).isBefore(LocalDate.now(clock))) {
                throw new BusinessException("Attendance can only be edited within " + editDays + " days of the class.");
            }
        }
        session.setTopic(topic == null || topic.isBlank() ? null : topic.trim());
        AttendanceSession saved = sessions.save(session);
        List<Enrollment> students = enrollmentService.studentsOf(offeringId);
        for (Enrollment e : students) {
            AttendanceStatus status = marks.getOrDefault(e.getId(), AttendanceStatus.ABSENT);
            AttendanceRecord r = records.findBySessionIdAndEnrollmentId(saved.getId(), e.getId()).orElseGet(AttendanceRecord::new);
            r.setSession(saved);
            r.setEnrollment(e);
            r.setStatus(status);
            records.save(r);
        }
        audit.record(sessionId == null ? "TAKE_ATTENDANCE" : "EDIT_ATTENDANCE", "OFFERING", offeringId,
                saved.getClassDate() + " class " + saved.getSlot() + ", " + students.size() + " students");
        warnLowAttendance(students);
        return saved;
    }

    void validateDate(CourseOffering offering, LocalDate date) {
        if (date == null) {
            throw new BusinessException("Choose the class date.");
        }
        LocalDate today = LocalDate.now(clock);
        if (date.isAfter(today)) {
            throw new BusinessException("Attendance cannot be taken for a future date.");
        }
        if (date.isBefore(offering.getSemester().getStartDate()) || date.isAfter(offering.getSemester().getEndDate())) {
            throw new BusinessException("The date must be within the semester (" + offering.getSemester().getStartDate()
                    + " to " + offering.getSemester().getEndDate() + ").");
        }
        int editDays = settings.getInt(SettingsService.ATTENDANCE_EDIT_DAYS);
        if (date.plusDays(editDays).isBefore(today)) {
            throw new BusinessException("Attendance can only be recorded within " + editDays + " days of the class.");
        }
    }

    public int warningPercent() {
        return settings.getInt(SettingsService.ATTENDANCE_WARNING);
    }

    public Summary summary(Enrollment e) {
        long total = records.countByEnrollmentId(e.getId());
        return new Summary(e, total, records.countByEnrollmentIdAndStatus(e.getId(), AttendanceStatus.PRESENT),
                records.countByEnrollmentIdAndStatus(e.getId(), AttendanceStatus.LATE),
                records.countByEnrollmentIdAndStatus(e.getId(), AttendanceStatus.ABSENT));
    }

    /** Course-wise report: one summary per enrolled student. */
    public List<Summary> courseReport(Long offeringId) {
        List<Summary> list = new ArrayList<>();
        for (Enrollment e : enrollmentService.studentsOf(offeringId)) {
            list.add(summary(e));
        }
        return list;
    }

    public List<AttendanceRecord> historyOf(Long enrollmentId) {
        return records.findByEnrollmentIdOrderBySessionClassDateDesc(enrollmentId);
    }

    private void warnLowAttendance(List<Enrollment> students) {
        int threshold = settings.getInt(SettingsService.ATTENDANCE_WARNING);
        for (Enrollment e : students) {
            Summary s = summary(e);
            // Alert once the student has had a few classes and drops below the threshold.
            if (s.classes() >= 4 && s.percent().compareTo(BigDecimal.valueOf(threshold)) < 0
                    && s.classes() % 4 == 0) {
                notifications.notify(e.getStudent().getId(),
                        "Attendance alert: " + e.getOffering().getCourse().getCode(),
                        "Your attendance is " + s.percent() + "%, below the required " + threshold + "%.",
                        "/student/attendance");
            }
        }
    }
}
