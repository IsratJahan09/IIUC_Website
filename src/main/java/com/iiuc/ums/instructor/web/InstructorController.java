package com.iiuc.ums.instructor.web;

import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.attendance.entity.AttendanceSession;
import com.iiuc.ums.attendance.entity.AttendanceStatus;
import com.iiuc.ums.attendance.service.AttendanceService;
import com.iiuc.ums.coursework.dto.AssignmentForm;
import com.iiuc.ums.coursework.dto.MaterialForm;
import com.iiuc.ums.coursework.entity.Assignment;
import com.iiuc.ums.coursework.entity.MaterialKind;
import com.iiuc.ums.coursework.entity.Submission;
import com.iiuc.ums.coursework.service.CourseworkService;
import com.iiuc.ums.dashboard.service.DashboardService;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.service.CourseAccess;
import com.iiuc.ums.enrollment.service.EnrollmentService;
import com.iiuc.ums.enrollment.service.OfferingService;
import com.iiuc.ums.reports.service.ReportService;
import com.iiuc.ums.results.service.ResultService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.shared.web.Downloads;
import com.iiuc.ums.shared.web.Flash;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The instructor portal. Every course URL goes through {@link CourseAccess#requireInstructorOf},
 * so a teacher can only see and change sections assigned to them (others get 404).
 * Anything posted here (announcements, materials, assignments, grades, results) reaches the
 * students enrolled in that section for that semester through notifications.
 */
@Controller
@RequestMapping("/instructor")
public class InstructorController {

    private final DashboardService dashboard;
    private final OfferingService offerings;
    private final EnrollmentService enrollments;
    private final CourseAccess access;
    private final CourseworkService coursework;
    private final AttendanceService attendance;
    private final ResultService results;
    private final ReportService reports;
    private final Clock clock;
    private final CommunicationService communication;

    public InstructorController(DashboardService dashboard, OfferingService offerings, EnrollmentService enrollments,
                                CourseAccess access, CourseworkService coursework, AttendanceService attendance,
                                ResultService results, ReportService reports, Clock clock,
                                CommunicationService communication) {
        this.dashboard = dashboard;
        this.offerings = offerings;
        this.enrollments = enrollments;
        this.access = access;
        this.coursework = coursework;
        this.attendance = attendance;
        this.results = results;
        this.reports = reports;
        this.clock = clock;
        this.communication = communication;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal UserPrincipal me, Model model) {
        List<CourseOffering> current = dashboard.instructorCourses(me.getId());
        model.addAttribute("semester", dashboard.currentSemester().orElse(null));
        model.addAttribute("courses", current);
        model.addAttribute("counts", countsOf(current));
        model.addAttribute("week", offerings.timetable(current));
        model.addAttribute("days", OfferingService.WEEK_ORDER);
        model.addAttribute("today", LocalDate.now(clock).getDayOfWeek());
        model.addAttribute("notices", communication.latestNoticesFor(me.getRole()));
        model.addAttribute("activeNav", "dashboard");
        return "dashboard/instructor";
    }

    private Map<Long, Long> countsOf(List<CourseOffering> list) {
        Map<Long, Long> counts = new HashMap<>();
        list.forEach(o -> counts.put(o.getId(), offerings.enrolledCount(o.getId())));
        return counts;
    }

    @GetMapping("/courses")
    public String courses(@AuthenticationPrincipal UserPrincipal me, Model model) {
        List<CourseOffering> all = offerings.byInstructor(me.getId());
        model.addAttribute("courses", all);
        model.addAttribute("counts", countsOf(all));
        model.addAttribute("activeNav", "courses");
        return "instructor/courses";
    }

    @GetMapping("/timetable")
    public String timetable(@AuthenticationPrincipal UserPrincipal me, Model model) {
        List<CourseOffering> current = dashboard.instructorCourses(me.getId());
        model.addAttribute("semester", dashboard.currentSemester().orElse(null));
        model.addAttribute("week", offerings.timetable(current));
        model.addAttribute("days", OfferingService.WEEK_ORDER);
        model.addAttribute("activeNav", "timetable");
        return "instructor/timetable";
    }

    // ------------------------------------------------------------------ course workspace

    @GetMapping("/courses/{id}")
    public String course(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                         @RequestParam(defaultValue = "stream") String tab, Model model) {
        CourseOffering offering = access.requireInstructorOf(id, me.getId());
        model.addAttribute("offering", offering);
        model.addAttribute("tab", tab);
        model.addAttribute("schedules", offerings.schedulesOf(id));
        model.addAttribute("students", enrollments.studentsOf(id));
        model.addAttribute("materials", coursework.materialsOf(id));
        model.addAttribute("assignments", coursework.assignmentsOf(id));
        model.addAttribute("sessions", attendance.sessionsOf(id));
        model.addAttribute("attendanceReport", attendance.courseReport(id));
        model.addAttribute("warning", attendance.warningPercent());
        model.addAttribute("kinds", MaterialKind.values());
        if (!model.containsAttribute("materialForm")) {
            MaterialForm f = new MaterialForm();
            f.setKind(MaterialKind.ANNOUNCEMENT);
            model.addAttribute("materialForm", f);
        }
        model.addAttribute("activeNav", "courses");
        return "instructor/course";
    }

    @PostMapping("/courses/{id}/materials")
    public String postMaterial(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                               @Valid @ModelAttribute("materialForm") MaterialForm form, BindingResult binding,
                               @RequestParam(value = "file", required = false) MultipartFile file,
                               Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                coursework.postMaterial(me.getId(), id, form, file);
                redirect.addFlashAttribute("successMessage",
                        "Posted. Every student enrolled in this section has been notified.");
                return "redirect:/instructor/courses/" + id;
            } catch (BusinessException ex) {
                binding.reject("post", ex.getMessage());
            }
        }
        return course(me, id, "stream", model);
    }

    @PostMapping("/courses/{id}/materials/{materialId}/delete")
    public String deleteMaterial(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                                 @PathVariable Long materialId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            coursework.deleteMaterial(me.getId(), materialId);
            return "Post deleted.";
        });
        return "redirect:/instructor/courses/" + id;
    }

    // ------------------------------------------------------------------ assignments

    @GetMapping("/courses/{id}/assignments/new")
    public String newAssignment(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id, Model model) {
        model.addAttribute("offering", access.requireInstructorOf(id, me.getId()));
        AssignmentForm f = new AssignmentForm();
        f.setMaxMarks(BigDecimal.TEN);
        f.setDueAt(java.time.LocalDateTime.now(clock).plusDays(7).withHour(23).withMinute(59).withSecond(0).withNano(0));
        model.addAttribute("form", f);
        model.addAttribute("assignmentId", null);
        model.addAttribute("activeNav", "courses");
        return "instructor/assignment-form";
    }

    @GetMapping("/assignments/{assignmentId}/edit")
    public String editAssignment(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long assignmentId, Model model) {
        Assignment a = coursework.assignment(assignmentId);
        model.addAttribute("offering", access.requireInstructorOf(a.getOffering().getId(), me.getId()));
        AssignmentForm f = new AssignmentForm();
        f.setTitle(a.getTitle());
        f.setDescription(a.getDescription());
        f.setDueAt(a.getDueAt());
        f.setMaxMarks(a.getMaxMarks());
        f.setAllowLate(a.isAllowLate());
        f.setAllowResubmission(a.isAllowResubmission());
        model.addAttribute("form", f);
        model.addAttribute("assignmentId", assignmentId);
        model.addAttribute("assignment", a);
        model.addAttribute("activeNav", "courses");
        return "instructor/assignment-form";
    }

    @PostMapping({"/courses/{id}/assignments", "/courses/{id}/assignments/{assignmentId}"})
    public String saveAssignment(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                                 @PathVariable(required = false) Long assignmentId,
                                 @Valid @ModelAttribute("form") AssignmentForm form, BindingResult binding,
                                 @RequestParam(value = "file", required = false) MultipartFile file,
                                 Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                Assignment saved = coursework.saveAssignment(me.getId(), id, assignmentId, form, file);
                redirect.addFlashAttribute("successMessage", assignmentId == null
                        ? "Assignment published. Enrolled students have been notified." : "Assignment updated.");
                return "redirect:/instructor/assignments/" + saved.getId();
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        model.addAttribute("offering", access.requireInstructorOf(id, me.getId()));
        model.addAttribute("assignmentId", assignmentId);
        model.addAttribute("activeNav", "courses");
        return "instructor/assignment-form";
    }

    @GetMapping("/assignments/{assignmentId}")
    public String submissions(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long assignmentId, Model model) {
        Assignment a = coursework.assignment(assignmentId);
        CourseOffering offering = access.requireInstructorOf(a.getOffering().getId(), me.getId());
        List<Submission> subs = coursework.submissionsOf(assignmentId);
        model.addAttribute("offering", offering);
        model.addAttribute("assignment", a);
        model.addAttribute("submissions", subs);
        model.addAttribute("enrolledCount", offerings.enrolledCount(offering.getId()));
        model.addAttribute("activeNav", "courses");
        return "instructor/submissions";
    }

    @PostMapping("/submissions/{submissionId}/grade")
    public String grade(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long submissionId,
                        @RequestParam BigDecimal marks, @RequestParam(required = false) String feedback,
                        RedirectAttributes redirect) {
        Submission s = coursework.submission(submissionId);
        Flash.attempt(redirect, () -> {
            coursework.grade(me.getId(), submissionId, marks, feedback);
            return "Marks saved for " + s.getStudent().getFullName() + ".";
        });
        return "redirect:/instructor/assignments/" + s.getAssignment().getId();
    }

    // ------------------------------------------------------------------ attendance

    @GetMapping({"/courses/{id}/attendance/new", "/courses/{id}/attendance/{sessionId}"})
    public String attendanceForm(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                                 @PathVariable(required = false) Long sessionId, Model model) {
        CourseOffering offering = access.requireInstructorOf(id, me.getId());
        model.addAttribute("offering", offering);
        model.addAttribute("students", enrollments.studentsOf(id));
        model.addAttribute("statuses", AttendanceStatus.values());
        if (sessionId != null) {
            AttendanceSession session = attendance.session(sessionId, me.getId());
            model.addAttribute("session", session);
            model.addAttribute("marks", attendance.marksOf(sessionId));
        } else {
            model.addAttribute("marks", Map.of());
            model.addAttribute("today", LocalDate.now(clock));
        }
        model.addAttribute("activeNav", "courses");
        return "instructor/attendance-form";
    }

    @PostMapping({"/courses/{id}/attendance", "/courses/{id}/attendance/{sessionId}"})
    public String saveAttendance(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                                 @PathVariable(required = false) Long sessionId,
                                 @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate classDate,
                                 @RequestParam(defaultValue = "1") int slot,
                                 @RequestParam(required = false) String topic,
                                 @RequestParam Map<String, String> params, RedirectAttributes redirect) {
        Map<Long, AttendanceStatus> marks = new HashMap<>();
        params.forEach((k, v) -> {
            if (k.startsWith("status_")) {
                try {
                    marks.put(Long.valueOf(k.substring(7)), AttendanceStatus.valueOf(v));
                } catch (IllegalArgumentException ignored) {
                    // unknown value: the service marks the student ABSENT
                }
            }
        });
        boolean ok = Flash.attempt(redirect, () -> {
            attendance.save(me.getId(), id, sessionId, classDate, slot, topic, marks);
            return "Attendance saved.";
        });
        if (!ok) {
            return sessionId == null ? "redirect:/instructor/courses/" + id + "/attendance/new"
                    : "redirect:/instructor/courses/" + id + "/attendance/" + sessionId;
        }
        return "redirect:/instructor/courses/" + id + "?tab=attendance";
    }

    @GetMapping("/courses/{id}/attendance/export")
    public ResponseEntity<byte[]> exportAttendance(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id) {
        CourseOffering offering = access.requireInstructorOf(id, me.getId());
        return Downloads.excel(reports.toExcel(reports.attendanceReport(offering)),
                "attendance-" + offering.getCourse().getCode() + "-" + offering.getSection() + ".xlsx");
    }

    // ------------------------------------------------------------------ marks & results

    @GetMapping("/courses/{id}/marks")
    public String marks(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id, Model model) {
        CourseOffering offering = access.requireInstructorOf(id, me.getId());
        model.addAttribute("offering", offering);
        model.addAttribute("rows", results.sheet(id));
        model.addAttribute("attendance", attendance.courseReport(id).stream()
                .collect(java.util.stream.Collectors.toMap(s -> s.enrollment().getId(), s -> s)));
        model.addAttribute("scale", results.gradeScale());
        model.addAttribute("activeNav", "courses");
        return "instructor/marks";
    }

    @PostMapping("/courses/{id}/marks")
    public String saveMarks(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                            @RequestParam Map<String, String> params, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            Map<Long, ResultService.MarksInput> marks = new HashMap<>();
            for (var e : results.sheet(id)) {
                Long eid = e.enrollment().getId();
                marks.put(eid, new ResultService.MarksInput(
                        decimal(params.get("att_" + eid)), decimal(params.get("ct_" + eid)),
                        decimal(params.get("mid_" + eid)), decimal(params.get("fin_" + eid))));
            }
            results.saveMarks(me.getId(), id, marks);
            return "Marks saved. Submit them to the controller of examinations when complete.";
        });
        return "redirect:/instructor/courses/" + id + "/marks";
    }

    @PostMapping("/courses/{id}/marks/submit")
    public String submitMarks(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            results.submit(me.getId(), id);
            return "Results submitted for publication. They are now locked.";
        });
        return "redirect:/instructor/courses/" + id + "/marks";
    }

    private static BigDecimal decimal(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException ex) {
            throw new BusinessException("Marks must be numbers (found \"" + value + "\").");
        }
    }
}
