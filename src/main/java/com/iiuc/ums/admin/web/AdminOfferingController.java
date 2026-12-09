package com.iiuc.ums.admin.web;

import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.academics.service.AcademicService;
import com.iiuc.ums.attendance.service.AttendanceService;
import com.iiuc.ums.enrollment.dto.OfferingForm;
import com.iiuc.ums.enrollment.dto.ScheduleForm;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.OfferingStatus;
import com.iiuc.ums.enrollment.service.EnrollmentService;
import com.iiuc.ums.enrollment.service.OfferingService;
import com.iiuc.ums.results.service.ResultService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.web.Flash;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.DayOfWeek;
import java.util.List;

/** Admin: course offerings (sections) per semester, instructor assignment, class schedules, results publication. */
@Controller
@RequestMapping("/admin")
public class AdminOfferingController {

    private final OfferingService offerings;
    private final AcademicService academics;
    private final EnrollmentService enrollments;
    private final AttendanceService attendance;
    private final ResultService results;

    public AdminOfferingController(OfferingService offerings, AcademicService academics, EnrollmentService enrollments,
                                   AttendanceService attendance, ResultService results) {
        this.offerings = offerings;
        this.academics = academics;
        this.enrollments = enrollments;
        this.attendance = attendance;
        this.results = results;
    }

    private Semester chosenSemester(Long semesterId) {
        if (semesterId != null) {
            return academics.semester(semesterId);
        }
        return academics.currentSemester().orElseGet(() -> academics.semesters().stream().findFirst().orElse(null));
    }

    @GetMapping("/offerings")
    public String list(@RequestParam(required = false) Long semesterId, Model model) {
        Semester semester = chosenSemester(semesterId);
        List<CourseOffering> list = semester == null ? List.of() : offerings.bySemester(semester.getId());
        model.addAttribute("semester", semester);
        model.addAttribute("semesters", academics.semesters());
        model.addAttribute("offerings", list);
        model.addAttribute("counts", list.stream().collect(java.util.stream.Collectors.toMap(CourseOffering::getId,
                o -> offerings.enrolledCount(o.getId()))));
        model.addAttribute("activeNav", "offerings");
        return "admin/offerings";
    }

    @GetMapping("/offerings/new")
    public String newForm(@RequestParam(required = false) Long semesterId, Model model) {
        OfferingForm f = new OfferingForm();
        f.setSemesterId(semesterId);
        f.setCapacity(40);
        f.setSection("A");
        model.addAttribute("form", f);
        return formView(null, model);
    }

    @GetMapping("/offerings/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        CourseOffering o = offerings.offering(id);
        OfferingForm f = new OfferingForm();
        f.setCourseId(o.getCourse().getId());
        f.setSemesterId(o.getSemester().getId());
        f.setSection(o.getSection());
        f.setInstructorId(o.getInstructor() == null ? null : o.getInstructor().getId());
        f.setCapacity(o.getCapacity());
        f.setRoom(o.getRoom());
        model.addAttribute("form", f);
        return formView(id, model);
    }

    @PostMapping({"/offerings/new", "/offerings/{id}/edit"})
    public String save(@PathVariable(required = false) Long id, @Valid @ModelAttribute("form") OfferingForm form,
                       BindingResult binding, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                CourseOffering saved = offerings.save(id, form);
                redirect.addFlashAttribute("successMessage", "Offering saved.");
                return "redirect:/admin/offerings/" + saved.getId();
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        return formView(id, model);
    }

    private String formView(Long id, Model model) {
        model.addAttribute("offeringId", id);
        model.addAttribute("courses", academics.activeCourses());
        model.addAttribute("semesters", academics.semesters());
        model.addAttribute("instructors", offerings.activeInstructors());
        model.addAttribute("activeNav", "offerings");
        return "admin/offering-form";
    }

    @GetMapping("/offerings/{id}")
    public String detail(@PathVariable Long id, Model model) {
        CourseOffering o = offerings.offering(id);
        model.addAttribute("offering", o);
        model.addAttribute("schedules", offerings.schedulesOf(id));
        model.addAttribute("students", enrollments.studentsOf(id));
        model.addAttribute("attendance", attendance.courseReport(id));
        if (!model.containsAttribute("scheduleForm")) {
            model.addAttribute("scheduleForm", new ScheduleForm());
        }
        model.addAttribute("days", OfferingService.WEEK_ORDER);
        model.addAttribute("activeNav", "offerings");
        return "admin/offering-detail";
    }

    @PostMapping("/offerings/{id}/schedules")
    public String addSchedule(@PathVariable Long id, @Valid @ModelAttribute("scheduleForm") ScheduleForm form,
                              BindingResult binding, Model model, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return detail(id, model);
        }
        Flash.attempt(redirect, () -> {
            offerings.addSchedule(id, form);
            return "Class time added.";
        });
        return "redirect:/admin/offerings/" + id;
    }

    @PostMapping("/offerings/{id}/schedules/{scheduleId}/remove")
    public String removeSchedule(@PathVariable Long id, @PathVariable Long scheduleId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            offerings.removeSchedule(scheduleId);
            return "Class time removed.";
        });
        return "redirect:/admin/offerings/" + id;
    }

    @PostMapping("/offerings/{id}/status")
    public String status(@PathVariable Long id, @RequestParam OfferingStatus status, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            offerings.setStatus(id, status);
            return status == OfferingStatus.OPEN ? "Section opened for registration." : "Section closed for registration.";
        });
        return "redirect:/admin/offerings/" + id;
    }

    @GetMapping("/timetable")
    public String timetable(@RequestParam(required = false) Long semesterId, Model model) {
        Semester semester = chosenSemester(semesterId);
        model.addAttribute("semester", semester);
        model.addAttribute("semesters", academics.semesters());
        model.addAttribute("week", semester == null ? java.util.Map.<DayOfWeek, List<OfferingService.TimetableEntry>>of()
                : offerings.timetable(offerings.bySemester(semester.getId())));
        model.addAttribute("days", OfferingService.WEEK_ORDER);
        model.addAttribute("activeNav", "timetable");
        return "admin/timetable";
    }

    // ------------------------------------------------------------------ results

    @GetMapping("/results")
    public String resultsOverview(@RequestParam(required = false) Long semesterId, Model model) {
        Semester semester = chosenSemester(semesterId);
        model.addAttribute("semester", semester);
        model.addAttribute("semesters", academics.semesters());
        model.addAttribute("offerings", semester == null ? List.of() : results.awaitingPublication(semester.getId()));
        model.addAttribute("activeNav", "results");
        return "admin/results";
    }

    @GetMapping("/results/{offeringId}")
    public String resultSheet(@PathVariable Long offeringId, Model model) {
        model.addAttribute("offering", offerings.offering(offeringId));
        model.addAttribute("rows", results.sheet(offeringId));
        model.addAttribute("activeNav", "results");
        return "admin/result-sheet";
    }

    @PostMapping("/results/{offeringId}/publish")
    public String publish(@PathVariable Long offeringId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            results.publish(offeringId);
            return "Results published. Students have been notified.";
        });
        return "redirect:/admin/results/" + offeringId;
    }

    @PostMapping("/results/{offeringId}/reopen")
    public String reopen(@PathVariable Long offeringId, @RequestParam(required = false) String reason, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            results.reopen(offeringId, reason);
            return "Results re-opened for correction.";
        });
        return "redirect:/admin/results/" + offeringId;
    }
}
