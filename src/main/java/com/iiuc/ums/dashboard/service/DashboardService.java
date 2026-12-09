package com.iiuc.ums.dashboard.service;

import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.academics.repository.CourseRepository;
import com.iiuc.ums.academics.repository.DepartmentRepository;
import com.iiuc.ums.academics.repository.SemesterRepository;
import com.iiuc.ums.attendance.service.AttendanceService;
import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.coursework.entity.Assignment;
import com.iiuc.ums.coursework.entity.Submission;
import com.iiuc.ums.coursework.service.CourseworkService;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.repository.CourseOfferingRepository;
import com.iiuc.ums.enrollment.service.EnrollmentService;
import com.iiuc.ums.finance.entity.Invoice;
import com.iiuc.ums.finance.entity.Payment;
import com.iiuc.ums.finance.service.FinanceService;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.people.entity.StudentProfile;
import com.iiuc.ums.people.service.StudentProfileService;
import com.iiuc.ums.results.service.ResultService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Collects the real, database-backed numbers for each role's dashboard. Nothing is hard-coded.
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    /** Admin dashboard figures. */
    public record AdminStats(long students, long instructors, long staff, long departments, long courses,
                             long pendingRegistrations, BigDecimal collected, BigDecimal outstanding,
                             long pendingPayments, long openTickets, long unreadContact) {
    }

    /** An assignment with this student's submission (or null). */
    public record AssignmentStatus(Assignment assignment, Submission submission, boolean overdue) {
    }

    /** Student dashboard data. */
    public record StudentData(StudentProfile profile, Semester semester, List<Enrollment> enrollments,
                              BigDecimal enrolledCredits, ResultService.Transcript transcript,
                              List<AttendanceService.Summary> attendance, BigDecimal outstanding,
                              List<Payment> recentPayments, List<AssignmentStatus> upcomingAssignments,
                              int semesterNumber) {
    }

    private final UserRepository users;
    private final DepartmentRepository departments;
    private final CourseRepository courses;
    private final SemesterRepository semesters;
    private final CourseOfferingRepository offerings;
    private final EnrollmentService enrollments;
    private final StudentProfileService profiles;
    private final ResultService results;
    private final AttendanceService attendance;
    private final CourseworkService coursework;
    private final FinanceService finance;
    private final CommunicationService communication;
    private final Clock clock;

    public DashboardService(UserRepository users, DepartmentRepository departments, CourseRepository courses,
                            SemesterRepository semesters, CourseOfferingRepository offerings, EnrollmentService enrollments,
                            StudentProfileService profiles, ResultService results, AttendanceService attendance,
                            CourseworkService coursework, FinanceService finance, CommunicationService communication,
                            Clock clock) {
        this.users = users;
        this.departments = departments;
        this.courses = courses;
        this.semesters = semesters;
        this.offerings = offerings;
        this.enrollments = enrollments;
        this.profiles = profiles;
        this.results = results;
        this.attendance = attendance;
        this.coursework = coursework;
        this.finance = finance;
        this.communication = communication;
        this.clock = clock;
    }

    public Optional<Semester> currentSemester() {
        return semesters.findFirstByCurrentTrue();
    }

    public AdminStats adminStats() {
        FinanceService.Summary money = finance.summary();
        return new AdminStats(
                users.countByRoleAndStatus(Role.STUDENT, AccountStatus.ACTIVE),
                users.countByRoleAndStatus(Role.INSTRUCTOR, AccountStatus.ACTIVE),
                users.countByRoleAndStatus(Role.STAFF, AccountStatus.ACTIVE),
                departments.count(), courses.countByActiveTrue(),
                users.countByStatus(AccountStatus.PENDING_APPROVAL),
                money.collected(), money.outstanding(), money.pendingVerifications(),
                communication.openTicketCount(), communication.unhandledContactCount());
    }

    @Transactional
    public StudentData studentData(Long studentId) {
        StudentProfile profile = profiles.profileOf(studentId);
        Semester semester = currentSemester().orElse(null);
        List<Enrollment> current = semester == null ? List.of() : enrollments.enrollmentsOf(studentId, semester.getId());
        List<AttendanceService.Summary> att = current.stream().map(attendance::summary).toList();
        BigDecimal outstanding = finance.invoicesOf(studentId).stream()
                .map(i -> i.getPayable().subtract(i.getPaid())).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<Payment> payments = finance.paymentsOf(studentId);
        LocalDateTime now = LocalDateTime.now(clock);
        Set<Long> offeringIds = current.stream().map(e -> e.getOffering().getId()).collect(Collectors.toSet());
        Map<Long, Submission> mine = coursework.submissionsByStudent(studentId).stream()
                .collect(Collectors.toMap(s -> s.getAssignment().getId(), s -> s, (a, b) -> a));
        List<AssignmentStatus> upcoming = coursework.assignmentsFor(offeringIds).stream()
                .filter(a -> a.getDueAt().isAfter(now.minusDays(7)))
                .map(a -> new AssignmentStatus(a, mine.get(a.getId()), mine.get(a.getId()) == null && a.getDueAt().isBefore(now)))
                .limit(6).toList();
        Set<Long> semestersTaken = new HashSet<>();
        enrollments.allEnrollmentsOf(studentId).forEach(e -> semestersTaken.add(e.getOffering().getSemester().getId()));
        return new StudentData(profile, semester, current, enrollments.credits(current), results.transcript(studentId),
                att, outstanding, payments.size() > 3 ? payments.subList(0, 3) : payments, upcoming,
                Math.max(1, semestersTaken.size()));
    }

    public List<CourseOffering> instructorCourses(Long instructorId) {
        return currentSemester()
                .map(s -> offerings.findByInstructorIdAndSemesterId(instructorId, s.getId()))
                .orElse(List.of());
    }

    public List<Invoice> outstandingInvoices() {
        return finance.outstandingInvoices();
    }
}
