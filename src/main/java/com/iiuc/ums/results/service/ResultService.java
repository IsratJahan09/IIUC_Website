package com.iiuc.ums.results.service;

import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.communication.service.NotificationService;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.entity.ResultsStatus;
import com.iiuc.ums.enrollment.repository.CourseOfferingRepository;
import com.iiuc.ums.enrollment.service.CourseAccess;
import com.iiuc.ums.enrollment.service.EnrollmentService;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.results.entity.GradeScale;
import com.iiuc.ums.results.entity.Result;
import com.iiuc.ums.results.entity.ResultStatus;
import com.iiuc.ums.results.repository.GradeScaleRepository;
import com.iiuc.ums.results.repository.ResultRepository;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.mail.EmailMessage;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Marks entry (instructor), submission, publication (admin), GPA / CGPA and transcripts.
 * Students only ever see PUBLISHED results; published results are locked unless an admin
 * re-opens the course with a reason (audited).
 */
@Service
@Transactional(readOnly = true)
public class ResultService {

    /** Marks typed by the instructor for one student. */
    public record MarksInput(BigDecimal attendance, BigDecimal classTest, BigDecimal mid, BigDecimal fin) {
    }

    /** One line of the marks sheet. */
    public record SheetRow(Enrollment enrollment, Result result) {
    }

    /** One semester on a transcript. */
    public record SemesterBlock(Semester semester, List<Result> results, BigDecimal credits, BigDecimal gpa) {
    }

    /** Whole transcript. */
    public record Transcript(List<SemesterBlock> semesters, BigDecimal cgpa, BigDecimal creditsEarned,
                             BigDecimal creditsAttempted) {
    }

    private final ResultRepository results;
    private final GradeScaleRepository scale;
    private final CourseOfferingRepository offerings;
    private final EnrollmentService enrollmentService;
    private final CourseAccess access;
    private final UserRepository users;
    private final NotificationService notifications;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final Clock clock;

    public ResultService(ResultRepository results, GradeScaleRepository scale, CourseOfferingRepository offerings,
                         EnrollmentService enrollmentService, CourseAccess access, UserRepository users,
                         NotificationService notifications, ApplicationEventPublisher events, AuditService audit,
                         Clock clock) {
        this.results = results;
        this.scale = scale;
        this.offerings = offerings;
        this.enrollmentService = enrollmentService;
        this.access = access;
        this.users = users;
        this.notifications = notifications;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    public List<GradeScale> gradeScale() {
        return scale.findAllByOrderByMinMarkDesc();
    }

    public List<SheetRow> sheet(Long offeringId) {
        List<SheetRow> rows = new ArrayList<>();
        for (Enrollment e : enrollmentService.studentsOf(offeringId)) {
            rows.add(new SheetRow(e, results.findByEnrollmentId(e.getId()).orElse(null)));
        }
        return rows;
    }

    @Transactional
    public void saveMarks(Long instructorId, Long offeringId, Map<Long, MarksInput> marks) {
        CourseOffering offering = access.requireInstructorOf(offeringId, instructorId);
        if (offering.getResultsStatus() != ResultsStatus.OPEN) {
            throw new BusinessException("Results have been submitted and are locked. Ask the administration to re-open them.");
        }
        List<GradeScale> grades = gradeScale();
        for (Enrollment e : enrollmentService.studentsOf(offeringId)) {
            MarksInput in = marks.get(e.getId());
            if (in == null) {
                continue;
            }
            String who = e.getStudent().getStudentId();
            GradeCalculator.checkComponent("Attendance (" + who + ")", in.attendance(), GradeCalculator.MAX_ATTENDANCE);
            GradeCalculator.checkComponent("Class test (" + who + ")", in.classTest(), GradeCalculator.MAX_CLASS_TEST);
            GradeCalculator.checkComponent("Mid-term (" + who + ")", in.mid(), GradeCalculator.MAX_MID);
            GradeCalculator.checkComponent("Final (" + who + ")", in.fin(), GradeCalculator.MAX_FINAL);
            Result r = results.findByEnrollmentId(e.getId()).orElseGet(Result::new);
            r.setEnrollment(e);
            r.setAttendanceMarks(in.attendance());
            r.setClassTestMarks(in.classTest());
            r.setMidMarks(in.mid());
            r.setFinalMarks(in.fin());
            BigDecimal total = GradeCalculator.total(in.attendance(), in.classTest(), in.mid(), in.fin());
            r.setTotal(total);
            if (total != null) {
                GradeCalculator.Grade g = GradeCalculator.grade(total, grades);
                r.setLetter(g.letter());
                r.setGradePoint(g.point());
            } else {
                r.setLetter(null);
                r.setGradePoint(null);
            }
            r.setStatus(ResultStatus.DRAFT);
            results.save(r);
        }
        audit.record("SAVE_MARKS", "OFFERING", offeringId, null);
    }

    @Transactional
    public void submit(Long instructorId, Long offeringId) {
        CourseOffering offering = access.requireInstructorOf(offeringId, instructorId);
        if (offering.getResultsStatus() != ResultsStatus.OPEN) {
            throw new BusinessException("Results were already submitted.");
        }
        List<SheetRow> rows = sheet(offeringId);
        if (rows.isEmpty()) {
            throw new BusinessException("No students are enrolled.");
        }
        for (SheetRow row : rows) {
            if (row.result() == null || row.result().getTotal() == null) {
                throw new BusinessException("Enter all four marks for every student before submitting ("
                        + row.enrollment().getStudent().getStudentId() + " is incomplete).");
            }
            row.result().setStatus(ResultStatus.SUBMITTED);
        }
        offering.setResultsStatus(ResultsStatus.SUBMITTED);
        audit.record("SUBMIT_RESULTS", "OFFERING", offeringId, rows.size() + " students");
        notifications.notifyAll(users.findByRoleAndStatus(Role.ADMIN, AccountStatus.ACTIVE).stream().map(u -> u.getId()).toList(),
                "Results submitted: " + offering.getCourse().getCode() + " (" + offering.getSection() + ")",
                "Ready to review and publish.", "/admin/results");
    }

    public List<CourseOffering> awaitingPublication(Long semesterId) {
        return offerings.findBySemesterIdOrderByCourseCodeAscSectionAsc(semesterId);
    }

    @Transactional
    public void publish(Long offeringId) {
        CourseOffering offering = offerings.findById(offeringId).orElseThrow(() -> new ResourceNotFoundException("Not found"));
        if (offering.getResultsStatus() != ResultsStatus.SUBMITTED) {
            throw new BusinessException("Only submitted results can be published.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        for (Result r : results.findByEnrollmentOfferingId(offeringId)) {
            r.setStatus(ResultStatus.PUBLISHED);
            r.setPublishedAt(now);
            Long studentId = r.getEnrollment().getStudent().getId();
            notifications.notify(studentId, "Result published: " + offering.getCourse().getCode(),
                    "Your grade: " + r.getLetter(), "/student/results");
            events.publishEvent(new EmailMessage(r.getEnrollment().getStudent().getEmail(),
                    "Result published: " + offering.getCourse().getCode(), "notification",
                    Map.of("name", r.getEnrollment().getStudent().getFullName(),
                            "headline", "Your result for " + offering.getCourse().getCode() + " has been published.",
                            "detail", offering.getCourse().getTitle() + " - grade " + r.getLetter(),
                            "link", "/student/results")));
        }
        offering.setResultsStatus(ResultsStatus.PUBLISHED);
        audit.record("PUBLISH_RESULTS", "OFFERING", offeringId, offering.getCourse().getCode());
    }

    /** Admin re-opens results for correction (published grades are hidden again until re-published). */
    @Transactional
    public void reopen(Long offeringId, String reason) {
        if (reason == null || reason.trim().length() < 3) {
            throw new BusinessException("Please give a reason for re-opening.");
        }
        CourseOffering offering = offerings.findById(offeringId).orElseThrow(() -> new ResourceNotFoundException("Not found"));
        for (Result r : results.findByEnrollmentOfferingId(offeringId)) {
            r.setStatus(ResultStatus.DRAFT);
            r.setPublishedAt(null);
        }
        offering.setResultsStatus(ResultsStatus.OPEN);
        audit.record("REOPEN_RESULTS", "OFFERING", offeringId, reason.trim());
        if (offering.getInstructor() != null) {
            notifications.notify(offering.getInstructor().getId(), "Results re-opened: " + offering.getCourse().getCode(),
                    reason.trim(), "/instructor/courses/" + offeringId + "/results");
        }
    }

    /** Published results grouped by semester, with GPA per semester and CGPA (best attempt per course). */
    public Transcript transcript(Long studentId) {
        List<Result> published = new ArrayList<>(results.findByEnrollmentStudentIdAndStatus(studentId, ResultStatus.PUBLISHED));
        published.sort(Comparator.comparing((Result r) -> r.getEnrollment().getOffering().getSemester().getStartDate())
                .thenComparing(r -> r.getEnrollment().getOffering().getCourse().getCode()));
        Map<Long, SemesterBlock> blocks = new LinkedHashMap<>();
        Map<Long, List<Result>> bySemester = new LinkedHashMap<>();
        for (Result r : published) {
            bySemester.computeIfAbsent(r.getEnrollment().getOffering().getSemester().getId(), k -> new ArrayList<>()).add(r);
        }
        for (List<Result> list : bySemester.values()) {
            Semester s = list.get(0).getEnrollment().getOffering().getSemester();
            blocks.put(s.getId(), new SemesterBlock(s, list, credits(list), GradeCalculator.gpa(graded(list))));
        }
        // CGPA: best attempt per course
        Map<Long, Result> best = new LinkedHashMap<>();
        for (Result r : published) {
            Long courseId = r.getEnrollment().getOffering().getCourse().getId();
            Result prev = best.get(courseId);
            if (prev == null || r.getGradePoint().compareTo(prev.getGradePoint()) > 0) {
                best.put(courseId, r);
            }
        }
        List<Result> bestList = new ArrayList<>(best.values());
        BigDecimal earned = bestList.stream().filter(r -> r.getGradePoint().signum() > 0)
                .map(r -> r.getEnrollment().getOffering().getCourse().getCredits()).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Transcript(new ArrayList<>(blocks.values()), GradeCalculator.gpa(graded(bestList)), earned, credits(bestList));
    }

    public Optional<Result> publishedResult(Long enrollmentId) {
        return results.findByEnrollmentId(enrollmentId).filter(r -> r.getStatus() == ResultStatus.PUBLISHED);
    }

    private static List<GradeCalculator.Graded> graded(List<Result> list) {
        return list.stream().map(r -> new GradeCalculator.Graded(
                r.getEnrollment().getOffering().getCourse().getCredits(), r.getGradePoint())).toList();
    }

    private static BigDecimal credits(List<Result> list) {
        return list.stream().map(r -> r.getEnrollment().getOffering().getCourse().getCredits())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
