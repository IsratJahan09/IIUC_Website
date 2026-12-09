package com.iiuc.ums.enrollment.service;

import com.iiuc.ums.academics.service.AcademicService;
import com.iiuc.ums.communication.service.NotificationService;
import com.iiuc.ums.enrollment.dto.OfferingForm;
import com.iiuc.ums.enrollment.dto.ScheduleForm;
import com.iiuc.ums.enrollment.entity.ClassSchedule;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.EnrollmentStatus;
import com.iiuc.ums.enrollment.entity.OfferingStatus;
import com.iiuc.ums.enrollment.entity.ResultsStatus;
import com.iiuc.ums.enrollment.repository.ClassScheduleRepository;
import com.iiuc.ums.enrollment.repository.CourseOfferingRepository;
import com.iiuc.ums.enrollment.repository.EnrollmentRepository;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Course offerings (sections), instructor assignment, capacity and weekly class schedules.
 * Room and instructor double-bookings within a semester are rejected.
 */
@Service
@Transactional(readOnly = true)
public class OfferingService {

    /** One cell of a weekly timetable. */
    public record TimetableEntry(DayOfWeek day, LocalTime start, LocalTime end, String room, CourseOffering offering) {
    }

    private final CourseOfferingRepository offerings;
    private final ClassScheduleRepository schedules;
    private final EnrollmentRepository enrollments;
    private final UserRepository users;
    private final AcademicService academics;
    private final NotificationService notifications;
    private final AuditService audit;

    public OfferingService(CourseOfferingRepository offerings, ClassScheduleRepository schedules,
                           EnrollmentRepository enrollments, UserRepository users, AcademicService academics,
                           NotificationService notifications, AuditService audit) {
        this.offerings = offerings;
        this.schedules = schedules;
        this.enrollments = enrollments;
        this.users = users;
        this.academics = academics;
        this.notifications = notifications;
        this.audit = audit;
    }

    public CourseOffering offering(Long id) {
        return offerings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Course offering not found"));
    }

    public List<CourseOffering> bySemester(Long semesterId) {
        return offerings.findBySemesterIdOrderByCourseCodeAscSectionAsc(semesterId);
    }

    public List<CourseOffering> byInstructor(Long instructorId) {
        return offerings.findByInstructorIdOrderBySemesterStartDateDescCourseCodeAsc(instructorId);
    }

    public List<User> activeInstructors() {
        return users.findByRoleAndStatusOrderByFullNameAsc(Role.INSTRUCTOR, AccountStatus.ACTIVE);
    }

    public long enrolledCount(Long offeringId) {
        return enrollments.countByOfferingIdAndStatus(offeringId, EnrollmentStatus.ENROLLED);
    }

    @Transactional
    public CourseOffering save(Long id, OfferingForm f) {
        CourseOffering o = id == null ? new CourseOffering() : offering(id);
        String section = f.getSection().trim().toUpperCase(Locale.ROOT);
        boolean keyChanged = id == null || !o.getCourse().getId().equals(f.getCourseId())
                || !o.getSemester().getId().equals(f.getSemesterId()) || !o.getSection().equalsIgnoreCase(section);
        if (keyChanged && offerings.existsByCourseIdAndSemesterIdAndSectionIgnoreCase(f.getCourseId(), f.getSemesterId(), section)) {
            throw new BusinessException("This course already has section " + section + " in that semester.");
        }
        if (id != null && f.getCapacity() < enrolledCount(id)) {
            throw new BusinessException("Capacity cannot be lower than the " + enrolledCount(id) + " students already enrolled.");
        }
        Long previousInstructor = o.getInstructor() == null ? null : o.getInstructor().getId();
        o.setCourse(academics.course(f.getCourseId()));
        o.setSemester(academics.semester(f.getSemesterId()));
        o.setSection(section);
        o.setCapacity(f.getCapacity());
        o.setRoom(f.getRoom() == null || f.getRoom().isBlank() ? null : f.getRoom().trim());
        if (id == null) {
            o.setStatus(OfferingStatus.OPEN);
            o.setResultsStatus(ResultsStatus.OPEN);
        }
        User instructor = null;
        if (f.getInstructorId() != null) {
            instructor = users.findById(f.getInstructorId())
                    .filter(u -> u.getRole() == Role.INSTRUCTOR && u.getStatus() == AccountStatus.ACTIVE)
                    .orElseThrow(() -> new BusinessException("Choose an active instructor."));
            if (id != null) {
                checkInstructorFree(instructor.getId(), o, schedules.findByOfferingIdOrderByDayOfWeekAscStartTimeAsc(id));
            }
        }
        o.setInstructor(instructor);
        CourseOffering saved = offerings.save(o);
        audit.record(id == null ? "CREATE_OFFERING" : "UPDATE_OFFERING", "OFFERING", saved.getId(),
                saved.getCourse().getCode() + " " + section + " (" + saved.getSemester().getName() + ")");
        if (instructor != null && !Objects.equals(previousInstructor, instructor.getId())) {
            notifications.notify(instructor.getId(), "New course assigned: " + saved.getCourse().getCode(),
                    saved.getCourse().getTitle() + ", section " + section + ", " + saved.getSemester().getName(),
                    "/instructor/courses/" + saved.getId());
        }
        return saved;
    }

    @Transactional
    public void setStatus(Long id, OfferingStatus status) {
        CourseOffering o = offering(id);
        o.setStatus(status);
        audit.record("OFFERING_" + status.name(), "OFFERING", id, null);
    }

    // ------------------------------------------------------------------ schedules

    public List<ClassSchedule> schedulesOf(Long offeringId) {
        return schedules.findByOfferingIdOrderByDayOfWeekAscStartTimeAsc(offeringId);
    }

    @Transactional
    public ClassSchedule addSchedule(Long offeringId, ScheduleForm f) {
        CourseOffering o = offering(offeringId);
        if (!f.getEndTime().isAfter(f.getStartTime())) {
            throw new BusinessException("The class must end after it starts.");
        }
        if (f.getStartTime().isBefore(LocalTime.of(7, 0)) || f.getEndTime().isAfter(LocalTime.of(21, 0))) {
            throw new BusinessException("Classes must be between 07:00 and 21:00.");
        }
        String room = f.getRoom().trim().toUpperCase(Locale.ROOT);
        ClassSchedule candidate = new ClassSchedule();
        candidate.setOffering(o);
        candidate.setDayOfWeek(f.getDayOfWeek());
        candidate.setStartTime(f.getStartTime());
        candidate.setEndTime(f.getEndTime());
        candidate.setRoom(room);
        for (ClassSchedule other : schedules.findByOfferingSemesterIdAndDayOfWeek(o.getSemester().getId(), f.getDayOfWeek())) {
            if (!overlaps(candidate, other)) {
                continue;
            }
            if (other.getRoom().equalsIgnoreCase(room)) {
                throw new BusinessException("Room " + room + " is already booked by " + describe(other) + ".");
            }
            if (o.getInstructor() != null && other.getOffering().getInstructor() != null
                    && other.getOffering().getInstructor().getId().equals(o.getInstructor().getId())) {
                throw new BusinessException("The instructor already teaches " + describe(other) + " at that time.");
            }
            if (other.getOffering().getId().equals(offeringId)) {
                throw new BusinessException("This section already meets at that time.");
            }
        }
        ClassSchedule saved = schedules.save(candidate);
        audit.record("ADD_SCHEDULE", "OFFERING", offeringId, f.getDayOfWeek() + " " + f.getStartTime() + "-" + f.getEndTime() + " " + room);
        return saved;
    }

    @Transactional
    public void removeSchedule(Long scheduleId) {
        ClassSchedule s = schedules.findById(scheduleId).orElseThrow(() -> new ResourceNotFoundException("Not found"));
        schedules.delete(s);
        audit.record("REMOVE_SCHEDULE", "OFFERING", s.getOffering().getId(), s.getDayOfWeek() + " " + s.getStartTime());
    }

    /** Weekly timetable for a set of offerings, grouped by day (Saturday first, as in Bangladesh). */
    public Map<DayOfWeek, List<TimetableEntry>> timetable(Collection<CourseOffering> list) {
        Map<DayOfWeek, List<TimetableEntry>> week = new EnumMap<>(DayOfWeek.class);
        List<Long> ids = list.stream().map(CourseOffering::getId).toList();
        if (ids.isEmpty()) {
            return week;
        }
        for (ClassSchedule s : schedules.findByOfferingIdIn(ids)) {
            week.computeIfAbsent(s.getDayOfWeek(), d -> new ArrayList<>())
                    .add(new TimetableEntry(s.getDayOfWeek(), s.getStartTime(), s.getEndTime(), s.getRoom(), s.getOffering()));
        }
        week.values().forEach(l -> l.sort((a, b) -> a.start().compareTo(b.start())));
        return week;
    }

    public static final List<DayOfWeek> WEEK_ORDER = List.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);

    private void checkInstructorFree(Long instructorId, CourseOffering offering, List<ClassSchedule> mine) {
        for (ClassSchedule s : mine) {
            for (ClassSchedule other : schedules.findByOfferingSemesterIdAndDayOfWeek(offering.getSemester().getId(), s.getDayOfWeek())) {
                if (!other.getOffering().getId().equals(offering.getId()) && overlaps(s, other)
                        && other.getOffering().getInstructor() != null
                        && other.getOffering().getInstructor().getId().equals(instructorId)) {
                    throw new BusinessException("That instructor already teaches " + describe(other) + " at the same time.");
                }
            }
        }
    }

    /** Two classes on the same day overlap when each starts before the other ends. */
    public static boolean overlaps(ClassSchedule a, ClassSchedule b) {
        return a.getDayOfWeek() == b.getDayOfWeek()
                && a.getStartTime().isBefore(b.getEndTime()) && b.getStartTime().isBefore(a.getEndTime());
    }

    private static String describe(ClassSchedule s) {
        return s.getOffering().getCourse().getCode() + " (" + s.getOffering().getSection() + ") "
                + s.getStartTime() + "-" + s.getEndTime();
    }
}
