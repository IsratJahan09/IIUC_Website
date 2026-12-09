package com.iiuc.ums.enrollment.service;

import com.iiuc.ums.academics.entity.CoursePrerequisite;
import com.iiuc.ums.academics.entity.ProgramCourse;
import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.academics.repository.CoursePrerequisiteRepository;
import com.iiuc.ums.academics.repository.ProgramCourseRepository;
import com.iiuc.ums.academics.repository.SemesterRepository;
import com.iiuc.ums.communication.service.NotificationService;
import com.iiuc.ums.enrollment.entity.ClassSchedule;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.entity.EnrollmentStatus;
import com.iiuc.ums.enrollment.entity.OfferingStatus;
import com.iiuc.ums.enrollment.repository.ClassScheduleRepository;
import com.iiuc.ums.enrollment.repository.CourseOfferingRepository;
import com.iiuc.ums.enrollment.repository.EnrollmentRepository;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.people.entity.StudentProfile;
import com.iiuc.ums.people.repository.StudentProfileRepository;
import com.iiuc.ums.results.entity.ResultStatus;
import com.iiuc.ums.results.repository.ResultRepository;
import com.iiuc.ums.settings.service.SettingsService;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Course registration (enroll / drop) for students, in the current semester.
 * <p>
 * Rules, checked in this order, inside one transaction:
 * registration period, offering open, course in the student's program, no duplicate (same section or
 * same course in another section), prerequisites passed, credit limit, no timetable clash, and a free
 * seat - the offering row is locked (SELECT ... FOR UPDATE) so the last seat cannot be taken twice.
 */
@Service
@Transactional(readOnly = true)
public class EnrollmentService {

    /** One row of the "course registration" page. */
    public record OfferingOption(CourseOffering offering, int levelSemester, long enrolled, long seatsLeft,
                                 boolean alreadyEnrolled, List<String> missingPrerequisites,
                                 List<ClassSchedule> schedules) {
        public boolean isFull() {
            return seatsLeft <= 0;
        }
    }

    private final EnrollmentRepository enrollments;
    private final CourseOfferingRepository offerings;
    private final ClassScheduleRepository schedules;
    private final SemesterRepository semesters;
    private final ProgramCourseRepository programCourses;
    private final CoursePrerequisiteRepository prerequisites;
    private final ResultRepository results;
    private final StudentProfileRepository profiles;
    private final UserRepository users;
    private final SettingsService settings;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public EnrollmentService(EnrollmentRepository enrollments, CourseOfferingRepository offerings,
                             ClassScheduleRepository schedules, SemesterRepository semesters,
                             ProgramCourseRepository programCourses, CoursePrerequisiteRepository prerequisites,
                             ResultRepository results, StudentProfileRepository profiles, UserRepository users,
                             SettingsService settings, NotificationService notifications, AuditService audit,
                             Clock clock) {
        this.enrollments = enrollments;
        this.offerings = offerings;
        this.schedules = schedules;
        this.semesters = semesters;
        this.programCourses = programCourses;
        this.prerequisites = prerequisites;
        this.results = results;
        this.profiles = profiles;
        this.users = users;
        this.settings = settings;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    public Semester currentSemester() {
        return semesters.findFirstByCurrentTrue()
                .orElseThrow(() -> new BusinessException("No current semester has been set by the administration yet."));
    }

    public int maxCredits() {
        return settings.getInt(SettingsService.MAX_CREDITS);
    }

    public boolean isRegistrationOpen(Semester s) {
        LocalDate today = LocalDate.now(clock);
        return !today.isBefore(s.getEnrollmentStart()) && !today.isAfter(s.getEnrollmentEnd());
    }

    public boolean isDropAllowed(Semester s) {
        return !LocalDate.now(clock).isAfter(s.getAddDropEnd());
    }

    /** The student's active enrollments in a semester. */
    public List<Enrollment> enrollmentsOf(Long studentId, Long semesterId) {
        return enrollments.findByStudentIdAndStatusAndOfferingSemesterId(studentId, EnrollmentStatus.ENROLLED, semesterId);
    }

    public List<Enrollment> allEnrollmentsOf(Long studentId) {
        return enrollments.findByStudentIdAndStatusOrderByOfferingSemesterStartDateDesc(studentId, EnrollmentStatus.ENROLLED);
    }

    public List<Enrollment> studentsOf(Long offeringId) {
        return enrollments.findByOfferingIdAndStatusOrderByStudentStudentIdAsc(offeringId, EnrollmentStatus.ENROLLED);
    }

    public BigDecimal credits(List<Enrollment> list) {
        return list.stream().map(e -> e.getOffering().getCourse().getCredits()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Offerings of the current semester that belong to the student's program, with their status for this student. */
    public List<OfferingOption> availableFor(Long studentId) {
        Semester semester = currentSemester();
        StudentProfile profile = profiles.findByUserId(studentId).orElse(null);
        if (profile == null || profile.getProgram() == null) {
            return List.of();
        }
        Map<Long, ProgramCourse> curriculum = programCourses
                .findByProgramIdOrderByLevelSemesterAscCourseCodeAsc(profile.getProgram().getId()).stream()
                .collect(Collectors.toMap(pc -> pc.getCourse().getId(), Function.identity()));
        if (curriculum.isEmpty()) {
            return List.of();
        }
        List<OfferingOption> options = new ArrayList<>();
        for (CourseOffering o : offerings.findBySemesterIdAndCourseIdInOrderByCourseCodeAscSectionAsc(
                semester.getId(), curriculum.keySet())) {
            long count = enrollments.countByOfferingIdAndStatus(o.getId(), EnrollmentStatus.ENROLLED);
            boolean mine = enrollments.existsByStudentIdAndOfferingIdAndStatus(studentId, o.getId(), EnrollmentStatus.ENROLLED);
            options.add(new OfferingOption(o, curriculum.get(o.getCourse().getId()).getLevelSemester(), count,
                    o.getCapacity() - count, mine, missingPrerequisites(studentId, o.getCourse().getId()),
                    schedules.findByOfferingIdOrderByDayOfWeekAscStartTimeAsc(o.getId())));
        }
        options.sort((a, b) -> a.levelSemester() != b.levelSemester()
                ? Integer.compare(a.levelSemester(), b.levelSemester())
                : a.offering().getCourse().getCode().compareTo(b.offering().getCourse().getCode()));
        return options;
    }

    public List<String> missingPrerequisites(Long studentId, Long courseId) {
        List<String> missing = new ArrayList<>();
        for (CoursePrerequisite cp : prerequisites.findByCourseId(courseId)) {
            if (!results.hasPassed(studentId, cp.getPrerequisite().getId())) {
                missing.add(cp.getPrerequisite().getCode());
            }
        }
        return missing;
    }

    @Transactional
    public Enrollment enroll(Long studentId, Long offeringId) {
        User student = users.findById(studentId).orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        if (!student.isActive()) {
            throw new BusinessException("Only active student accounts can register for courses.");
        }
        StudentProfile profile = profiles.findByUserId(studentId).orElse(null);
        if (profile == null || profile.getProgram() == null) {
            throw new BusinessException("Your academic program has not been set yet. Please contact the administration.");
        }
        // Lock the offering row: concurrent enrollments for this section wait here.
        CourseOffering offering = offerings.findForUpdate(offeringId)
                .orElseThrow(() -> new ResourceNotFoundException("Course offering not found"));
        Semester semester = offering.getSemester();

        if (!semester.isCurrent()) {
            throw new BusinessException("You can only register for courses of the current semester.");
        }
        if (!isRegistrationOpen(semester)) {
            throw new BusinessException("Course registration for " + semester.getName() + " is open from "
                    + semester.getEnrollmentStart() + " to " + semester.getEnrollmentEnd() + ".");
        }
        if (offering.getStatus() != OfferingStatus.OPEN) {
            throw new BusinessException("This section is closed for registration.");
        }
        if (!programCourses.existsByProgramIdAndCourseId(profile.getProgram().getId(), offering.getCourse().getId())) {
            throw new BusinessException(offering.getCourse().getCode() + " is not part of your program.");
        }
        if (enrollments.existsByStudentIdAndOfferingIdAndStatus(studentId, offeringId, EnrollmentStatus.ENROLLED)) {
            throw new BusinessException("You are already enrolled in this course.");
        }
        if (enrollments.existsByStudentIdAndStatusAndOfferingSemesterIdAndOfferingCourseId(studentId,
                EnrollmentStatus.ENROLLED, semester.getId(), offering.getCourse().getId())) {
            throw new BusinessException("You are already enrolled in another section of " + offering.getCourse().getCode() + ".");
        }
        List<String> missing = missingPrerequisites(studentId, offering.getCourse().getId());
        if (!missing.isEmpty()) {
            throw new BusinessException("You must pass " + String.join(", ", missing) + " before taking "
                    + offering.getCourse().getCode() + ".");
        }
        List<Enrollment> current = enrollmentsOf(studentId, semester.getId());
        BigDecimal after = credits(current).add(offering.getCourse().getCredits());
        int max = settings.getInt(SettingsService.MAX_CREDITS);
        if (after.compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new BusinessException("This would take you to " + after.stripTrailingZeros().toPlainString()
                    + " credits; the maximum per semester is " + max + ".");
        }
        String clash = findClash(offeringId, current);
        if (clash != null) {
            throw new BusinessException("Time clash with " + clash + ".");
        }
        long taken = enrollments.countByOfferingIdAndStatus(offeringId, EnrollmentStatus.ENROLLED);
        if (taken >= offering.getCapacity()) {
            throw new BusinessException("This section is full (" + offering.getCapacity() + " seats).");
        }

        // Re-use a dropped row (the unique key is student + offering).
        Enrollment e = enrollments.findByStudentIdAndOfferingId(studentId, offeringId).orElseGet(Enrollment::new);
        e.setStudent(student);
        e.setOffering(offering);
        e.setStatus(EnrollmentStatus.ENROLLED);
        e.setEnrolledAt(LocalDateTime.now(clock));
        e.setDroppedAt(null);
        Enrollment saved = enrollments.save(e);
        audit.record("ENROLL", "OFFERING", offeringId, student.getStudentId() + " -> " + offering.getCourse().getCode());
        notifications.notify(studentId, "Enrollment confirmed: " + offering.getCourse().getCode(),
                offering.getCourse().getTitle() + ", section " + offering.getSection() + ", " + semester.getName(),
                "/student/courses/" + offeringId);
        return saved;
    }

    @Transactional
    public void drop(Long studentId, Long offeringId) {
        Enrollment e = enrollments.findByStudentIdAndOfferingId(studentId, offeringId)
                .filter(x -> x.getStatus() == EnrollmentStatus.ENROLLED)
                .orElseThrow(() -> new BusinessException("You are not enrolled in this course."));
        Semester semester = e.getOffering().getSemester();
        if (!semester.isCurrent() || !isDropAllowed(semester)) {
            throw new BusinessException("The add/drop period ended on " + semester.getAddDropEnd() + ".");
        }
        if (results.findByEnrollmentId(e.getId()).filter(r -> r.getStatus() == ResultStatus.PUBLISHED).isPresent()) {
            throw new BusinessException("A course with a published result cannot be dropped.");
        }
        e.setStatus(EnrollmentStatus.DROPPED);
        e.setDroppedAt(LocalDateTime.now(clock));
        audit.record("DROP", "OFFERING", offeringId, e.getStudent().getStudentId() + " dropped " + e.getOffering().getCourse().getCode());
        notifications.notify(studentId, "Course dropped: " + e.getOffering().getCourse().getCode(), null, "/student/registration");
    }

    /** Returns a description of the first clashing class, or null if none. */
    String findClash(Long offeringId, List<Enrollment> current) {
        List<ClassSchedule> newClasses = schedules.findByOfferingIdOrderByDayOfWeekAscStartTimeAsc(offeringId);
        for (Enrollment e : current) {
            for (ClassSchedule existing : schedules.findByOfferingIdOrderByDayOfWeekAscStartTimeAsc(e.getOffering().getId())) {
                for (ClassSchedule candidate : newClasses) {
                    if (OfferingService.overlaps(existing, candidate)) {
                        return e.getOffering().getCourse().getCode() + " on " + existing.getDayOfWeek() + " "
                                + existing.getStartTime() + "-" + existing.getEndTime();
                    }
                }
            }
        }
        return null;
    }
}
