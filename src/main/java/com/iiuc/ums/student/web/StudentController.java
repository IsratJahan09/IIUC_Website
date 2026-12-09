package com.iiuc.ums.student.web;

import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.attendance.service.AttendanceService;
import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.coursework.entity.Assignment;
import com.iiuc.ums.coursework.entity.Submission;
import com.iiuc.ums.coursework.service.CourseworkService;
import com.iiuc.ums.dashboard.service.DashboardService;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.service.CourseAccess;
import com.iiuc.ums.enrollment.service.EnrollmentService;
import com.iiuc.ums.enrollment.service.OfferingService;
import com.iiuc.ums.finance.dto.PaymentForm;
import com.iiuc.ums.finance.entity.Invoice;
import com.iiuc.ums.finance.entity.Payment;
import com.iiuc.ums.finance.entity.PaymentMethod;
import com.iiuc.ums.finance.entity.PaymentStatus;
import com.iiuc.ums.finance.service.FinanceService;
import com.iiuc.ums.people.dto.ProfileForm;
import com.iiuc.ums.people.service.StudentProfileService;
import com.iiuc.ums.results.service.ResultService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.shared.web.Flash;
import jakarta.validation.Valid;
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

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The student portal. Everything is scoped to the signed-in student: course pages require an
 * active enrollment in that section (CourseAccess), invoices and payments are filtered by owner.
 */
@Controller
@RequestMapping("/student")
public class StudentController {

    private final DashboardService dashboard;
    private final StudentProfileService profiles;
    private final EnrollmentService enrollments;
    private final OfferingService offerings;
    private final CourseAccess access;
    private final CourseworkService coursework;
    private final AttendanceService attendance;
    private final ResultService results;
    private final FinanceService finance;
    private final Clock clock;
    private final CommunicationService communication;

    public StudentController(DashboardService dashboard, StudentProfileService profiles, EnrollmentService enrollments,
                             OfferingService offerings, CourseAccess access, CourseworkService coursework,
                             AttendanceService attendance, ResultService results, FinanceService finance, Clock clock,
                             CommunicationService communication) {
        this.communication = communication;
        this.dashboard = dashboard;
        this.profiles = profiles;
        this.enrollments = enrollments;
        this.offerings = offerings;
        this.access = access;
        this.coursework = coursework;
        this.attendance = attendance;
        this.results = results;
        this.finance = finance;
        this.clock = clock;
    }

    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal UserPrincipal me, Model model) {
        model.addAttribute("data", dashboard.studentData(me.getId()));
        model.addAttribute("notices", communication.latestNoticesFor(me.getRole()));
        model.addAttribute("warning", attendance.warningPercent());
        model.addAttribute("activeNav", "dashboard");
        return "dashboard/student";
    }

    // ------------------------------------------------------------------ profile

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal UserPrincipal me, Model model) {
        var profile = profiles.profileOf(me.getId());
        model.addAttribute("profile", profile);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", profiles.formFor(profile));
        }
        model.addAttribute("activeNav", "profile");
        return "student/profile";
    }

    @PostMapping("/profile")
    public String saveProfile(@AuthenticationPrincipal UserPrincipal me, @Valid @ModelAttribute("form") ProfileForm form,
                              BindingResult binding, Model model, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return profile(me, model);
        }
        profiles.updateOwnProfile(me.getId(), form);
        redirect.addFlashAttribute("successMessage", "Profile updated.");
        return "redirect:/student/profile";
    }

    @PostMapping("/profile/photo")
    public String photo(@AuthenticationPrincipal UserPrincipal me, @RequestParam("photo") MultipartFile photo,
                        RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            profiles.updatePhoto(me.getId(), photo);
            return "Photo updated.";
        });
        return "redirect:/student/profile";
    }

    // ------------------------------------------------------------------ registration

    @GetMapping("/registration")
    public String registration(@AuthenticationPrincipal UserPrincipal me, Model model) {
        Semester semester = dashboard.currentSemester().orElse(null);
        model.addAttribute("semester", semester);
        if (semester != null) {
            List<Enrollment> mine = enrollments.enrollmentsOf(me.getId(), semester.getId());
            model.addAttribute("options", enrollments.availableFor(me.getId()));
            model.addAttribute("mine", mine);
            model.addAttribute("credits", enrollments.credits(mine));
            model.addAttribute("open", enrollments.isRegistrationOpen(semester));
            model.addAttribute("dropAllowed", enrollments.isDropAllowed(semester));
        }
        model.addAttribute("maxCredits", enrollments.maxCredits());
        model.addAttribute("activeNav", "registration");
        return "student/registration";
    }

    @PostMapping("/registration/{offeringId}/enroll")
    public String enroll(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long offeringId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            Enrollment e = enrollments.enroll(me.getId(), offeringId);
            return "Enrolled in " + e.getOffering().getCourse().getCode() + " (section " + e.getOffering().getSection() + ").";
        });
        return "redirect:/student/registration";
    }

    @PostMapping("/registration/{offeringId}/drop")
    public String drop(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long offeringId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            enrollments.drop(me.getId(), offeringId);
            return "Course dropped.";
        });
        return "redirect:/student/registration";
    }

    // ------------------------------------------------------------------ courses (the student <-> teacher link)

    @GetMapping("/courses")
    public String courses(@AuthenticationPrincipal UserPrincipal me, @RequestParam(required = false) Long semesterId, Model model) {
        List<Enrollment> all = enrollments.allEnrollmentsOf(me.getId());
        Map<Semester, List<Enrollment>> bySemester = all.stream().collect(Collectors.groupingBy(
                e -> e.getOffering().getSemester(), java.util.LinkedHashMap::new, Collectors.toList()));
        model.addAttribute("bySemester", bySemester);
        model.addAttribute("activeNav", "courses");
        return "student/courses";
    }

    @GetMapping("/courses/{offeringId}")
    public String course(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long offeringId, Model model) {
        Enrollment enrollment = access.requireEnrolled(offeringId, me.getId());
        CourseOffering offering = enrollment.getOffering();
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, Submission> mine = coursework.submissionsByStudent(me.getId()).stream()
                .collect(Collectors.toMap(s -> s.getAssignment().getId(), Function.identity(), (a, b) -> a));
        List<Assignment> assignments = coursework.assignmentsOf(offeringId);
        model.addAttribute("enrollment", enrollment);
        model.addAttribute("offering", offering);
        model.addAttribute("schedules", offerings.schedulesOf(offeringId));
        model.addAttribute("materials", coursework.materialsOf(offeringId));
        model.addAttribute("assignments", assignments.stream()
                .map(a -> new DashboardService.AssignmentStatus(a, mine.get(a.getId()),
                        mine.get(a.getId()) == null && a.getDueAt().isBefore(now)))
                .toList());
        model.addAttribute("attendance", attendance.summary(enrollment));
        model.addAttribute("attendanceHistory", attendance.historyOf(enrollment.getId()));
        model.addAttribute("result", results.publishedResult(enrollment.getId()).orElse(null));
        model.addAttribute("activeNav", "courses");
        return "student/course";
    }

    // ------------------------------------------------------------------ assignments

    @GetMapping("/assignments/{id}")
    public String assignment(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id, Model model) {
        Assignment a = coursework.assignment(id);
        access.requireEnrolled(a.getOffering().getId(), me.getId());
        model.addAttribute("assignment", a);
        model.addAttribute("submission", coursework.submissionOf(id, me.getId()).orElse(null));
        model.addAttribute("now", LocalDateTime.now(clock));
        model.addAttribute("activeNav", "courses");
        return "student/assignment";
    }

    @PostMapping("/assignments/{id}/submit")
    public String submit(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id,
                         @RequestParam("file") MultipartFile file, @RequestParam(required = false) String note,
                         RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            Submission s = coursework.submit(me.getId(), id, file, note);
            return s.isLate() ? "Submitted (marked late)." : "Submitted successfully.";
        });
        return "redirect:/student/assignments/" + id;
    }

    // ------------------------------------------------------------------ timetable / attendance / results

    @GetMapping("/timetable")
    public String timetable(@AuthenticationPrincipal UserPrincipal me, Model model) {
        Semester semester = dashboard.currentSemester().orElse(null);
        List<CourseOffering> mine = semester == null ? List.of()
                : enrollments.enrollmentsOf(me.getId(), semester.getId()).stream().map(Enrollment::getOffering).toList();
        model.addAttribute("semester", semester);
        model.addAttribute("week", offerings.timetable(mine));
        model.addAttribute("days", OfferingService.WEEK_ORDER);
        model.addAttribute("activeNav", "timetable");
        return "student/timetable";
    }

    @GetMapping("/attendance")
    public String attendance(@AuthenticationPrincipal UserPrincipal me, Model model) {
        Semester semester = dashboard.currentSemester().orElse(null);
        List<Enrollment> mine = semester == null ? List.of() : enrollments.enrollmentsOf(me.getId(), semester.getId());
        model.addAttribute("semester", semester);
        model.addAttribute("summaries", mine.stream().map(attendance::summary).toList());
        model.addAttribute("warning", attendance.warningPercent());
        model.addAttribute("activeNav", "attendance");
        return "student/attendance";
    }

    @GetMapping("/results")
    public String results(@AuthenticationPrincipal UserPrincipal me, Model model) {
        model.addAttribute("transcript", results.transcript(me.getId()));
        model.addAttribute("activeNav", "results");
        return "student/results";
    }

    @GetMapping("/transcript")
    public String transcript(@AuthenticationPrincipal UserPrincipal me, Model model) {
        model.addAttribute("transcript", results.transcript(me.getId()));
        model.addAttribute("profile", profiles.profileOf(me.getId()));
        model.addAttribute("generatedAt", LocalDateTime.now(clock));
        return "student/transcript";
    }

    // ------------------------------------------------------------------ fees & payments

    @GetMapping("/fees")
    public String fees(@AuthenticationPrincipal UserPrincipal me, Model model) {
        List<Invoice> invoices = finance.invoicesOf(me.getId());
        model.addAttribute("invoices", invoices);
        model.addAttribute("payable", invoices.stream().collect(Collectors.toMap(Invoice::getId, finance::payableNow)));
        model.addAttribute("payments", finance.paymentsOf(me.getId()));
        model.addAttribute("methods", PaymentMethod.values());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new PaymentForm());
        }
        model.addAttribute("activeNav", "fees");
        return "student/fees";
    }

    @GetMapping("/fees/invoices/{id}")
    public String invoice(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id, Model model) {
        Invoice inv = finance.invoice(id);
        if (!inv.getStudent().getId().equals(me.getId())) {
            throw new ResourceNotFoundException("Invoice not found");
        }
        model.addAttribute("invoice", inv);
        model.addAttribute("lines", finance.linesOf(id));
        model.addAttribute("payments", finance.paymentsOf(me.getId()).stream()
                .filter(p -> p.getInvoice().getId().equals(id)).toList());
        model.addAttribute("activeNav", "fees");
        return "student/invoice";
    }

    @PostMapping("/fees/pay")
    public String pay(@AuthenticationPrincipal UserPrincipal me, @Valid @ModelAttribute("form") PaymentForm form,
                      BindingResult binding, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                finance.submitPayment(me.getId(), form);
                redirect.addFlashAttribute("successMessage",
                        "Payment submitted. The accounts office will verify the transaction; you will be notified.");
                return "redirect:/student/fees";
            } catch (BusinessException ex) {
                binding.reject("pay", ex.getMessage());
            }
        }
        return fees(me, model);
    }

    @GetMapping("/fees/receipts/{paymentId}")
    public String receipt(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long paymentId, Model model) {
        Payment p = finance.payment(paymentId);
        if (!p.getStudent().getId().equals(me.getId()) || p.getStatus() != PaymentStatus.VERIFIED) {
            throw new ResourceNotFoundException("Receipt not found");
        }
        model.addAttribute("payment", p);
        return "finance/receipt";
    }
}
