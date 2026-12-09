package com.iiuc.ums.admin.web;

import com.iiuc.ums.academics.dto.CourseForm;
import com.iiuc.ums.academics.dto.DepartmentForm;
import com.iiuc.ums.academics.dto.ProgramForm;
import com.iiuc.ums.academics.dto.SemesterForm;
import com.iiuc.ums.academics.entity.Course;
import com.iiuc.ums.academics.entity.CourseType;
import com.iiuc.ums.academics.entity.Department;
import com.iiuc.ums.academics.entity.Program;
import com.iiuc.ums.academics.entity.ProgramLevel;
import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.academics.service.AcademicService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.web.Flash;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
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

/** Admin: departments, programs (with curriculum), semesters and courses (with prerequisites). */
@Controller
@RequestMapping("/admin/academics")
public class AdminAcademicController {

    private final AcademicService academics;

    public AdminAcademicController(AcademicService academics) {
        this.academics = academics;
    }

    // ------------------------------------------------------------------ departments

    @GetMapping("/departments")
    public String departments(Model model) {
        model.addAttribute("departments", academics.departments());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new DepartmentForm());
        }
        model.addAttribute("activeNav", "departments");
        return "admin/academics/departments";
    }

    @GetMapping("/departments/{id}/edit")
    public String editDepartment(@PathVariable Long id, Model model) {
        Department d = academics.department(id);
        DepartmentForm f = new DepartmentForm();
        f.setCode(d.getCode());
        f.setName(d.getName());
        f.setFaculty(d.getFaculty());
        model.addAttribute("form", f);
        model.addAttribute("editId", id);
        return departments(model);
    }

    @PostMapping({"/departments", "/departments/{id}"})
    public String saveDepartment(@PathVariable(required = false) Long id, @Valid @ModelAttribute("form") DepartmentForm form,
                                 BindingResult binding, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                academics.saveDepartment(id, form);
                redirect.addFlashAttribute("successMessage", "Department saved.");
                return "redirect:/admin/academics/departments";
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        model.addAttribute("editId", id);
        return departments(model);
    }

    // ------------------------------------------------------------------ programs

    @GetMapping("/programs")
    public String programs(Model model) {
        model.addAttribute("programs", academics.programs());
        model.addAttribute("departments", academics.departments());
        model.addAttribute("levels", ProgramLevel.values());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new ProgramForm());
        }
        model.addAttribute("activeNav", "programs");
        return "admin/academics/programs";
    }

    @GetMapping("/programs/{id}/edit")
    public String editProgram(@PathVariable Long id, Model model) {
        Program p = academics.program(id);
        ProgramForm f = new ProgramForm();
        f.setCode(p.getCode());
        f.setName(p.getName());
        f.setDepartmentId(p.getDepartment().getId());
        f.setLevel(p.getLevel());
        f.setTotalCredits(p.getTotalCredits());
        f.setDurationSemesters(p.getDurationSemesters());
        model.addAttribute("form", f);
        model.addAttribute("editId", id);
        return programs(model);
    }

    @PostMapping({"/programs", "/programs/{id}"})
    public String saveProgram(@PathVariable(required = false) Long id, @Valid @ModelAttribute("form") ProgramForm form,
                              BindingResult binding, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                academics.saveProgram(id, form);
                redirect.addFlashAttribute("successMessage", "Program saved.");
                return "redirect:/admin/academics/programs";
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        model.addAttribute("editId", id);
        return programs(model);
    }

    @GetMapping("/programs/{id}/curriculum")
    public String curriculum(@PathVariable Long id, Model model) {
        model.addAttribute("program", academics.program(id));
        model.addAttribute("curriculum", academics.curriculum(id));
        model.addAttribute("courses", academics.activeCourses());
        model.addAttribute("activeNav", "programs");
        return "admin/academics/curriculum";
    }

    @PostMapping("/programs/{id}/curriculum")
    public String addToCurriculum(@PathVariable Long id, @RequestParam Long courseId, @RequestParam int levelSemester,
                                  RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            academics.addCourseToProgram(id, courseId, levelSemester);
            return "Course added to the program.";
        });
        return "redirect:/admin/academics/programs/" + id + "/curriculum";
    }

    @PostMapping("/programs/{id}/curriculum/{rowId}/remove")
    public String removeFromCurriculum(@PathVariable Long id, @PathVariable Long rowId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            academics.removeCourseFromProgram(rowId);
            return "Course removed from the program.";
        });
        return "redirect:/admin/academics/programs/" + id + "/curriculum";
    }

    // ------------------------------------------------------------------ semesters

    @GetMapping("/semesters")
    public String semesters(Model model) {
        model.addAttribute("semesters", academics.semesters());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new SemesterForm());
        }
        model.addAttribute("activeNav", "semesters");
        return "admin/academics/semesters";
    }

    @GetMapping("/semesters/{id}/edit")
    public String editSemester(@PathVariable Long id, Model model) {
        Semester s = academics.semester(id);
        SemesterForm f = new SemesterForm();
        f.setName(s.getName());
        f.setStartDate(s.getStartDate());
        f.setEndDate(s.getEndDate());
        f.setEnrollmentStart(s.getEnrollmentStart());
        f.setEnrollmentEnd(s.getEnrollmentEnd());
        f.setAddDropEnd(s.getAddDropEnd());
        model.addAttribute("form", f);
        model.addAttribute("editId", id);
        return semesters(model);
    }

    @PostMapping({"/semesters", "/semesters/{id}"})
    public String saveSemester(@PathVariable(required = false) Long id, @Valid @ModelAttribute("form") SemesterForm form,
                               BindingResult binding, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                academics.saveSemester(id, form);
                redirect.addFlashAttribute("successMessage", "Semester saved.");
                return "redirect:/admin/academics/semesters";
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        model.addAttribute("editId", id);
        return semesters(model);
    }

    @PostMapping("/semesters/{id}/current")
    public String makeCurrent(@PathVariable Long id, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            academics.makeCurrent(id);
            return "Current semester updated.";
        });
        return "redirect:/admin/academics/semesters";
    }

    // ------------------------------------------------------------------ courses

    @GetMapping("/courses")
    public String courses(@RequestParam(required = false) Long departmentId, @RequestParam(required = false) String q,
                          @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("courses", academics.searchCourses(departmentId, q,
                PageRequest.of(Math.max(page, 0), 20, Sort.by("code"))));
        model.addAttribute("departments", academics.departments());
        model.addAttribute("departmentId", departmentId);
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("activeNav", "courses");
        return "admin/academics/courses";
    }

    @GetMapping("/courses/new")
    public String newCourse(Model model) {
        CourseForm f = new CourseForm();
        f.setActive(true);
        model.addAttribute("form", f);
        return courseForm(null, model);
    }

    @GetMapping("/courses/{id}")
    public String editCourse(@PathVariable Long id, Model model) {
        Course c = academics.course(id);
        CourseForm f = new CourseForm();
        f.setCode(c.getCode());
        f.setTitle(c.getTitle());
        f.setCredits(c.getCredits());
        f.setCourseType(c.getCourseType());
        f.setDepartmentId(c.getDepartment().getId());
        f.setDescription(c.getDescription());
        f.setActive(c.isActive());
        model.addAttribute("form", f);
        return courseForm(id, model);
    }

    @PostMapping({"/courses/new", "/courses/{id}"})
    public String saveCourse(@PathVariable(required = false) Long id, @Valid @ModelAttribute("form") CourseForm form,
                             BindingResult binding, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                Course saved = academics.saveCourse(id, form);
                redirect.addFlashAttribute("successMessage", "Course " + saved.getCode() + " saved.");
                return "redirect:/admin/academics/courses/" + saved.getId();
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        return courseForm(id, model);
    }

    private String courseForm(Long id, Model model) {
        model.addAttribute("courseId", id);
        model.addAttribute("departments", academics.departments());
        model.addAttribute("types", CourseType.values());
        if (id != null) {
            model.addAttribute("prerequisites", academics.prerequisitesOf(id));
            model.addAttribute("allCourses", academics.activeCourses());
        }
        model.addAttribute("activeNav", "courses");
        return "admin/academics/course-form";
    }

    @PostMapping("/courses/{id}/prerequisites")
    public String addPrerequisite(@PathVariable Long id, @RequestParam Long prerequisiteId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            academics.addPrerequisite(id, prerequisiteId);
            return "Prerequisite added.";
        });
        return "redirect:/admin/academics/courses/" + id;
    }

    @PostMapping("/courses/{id}/prerequisites/{rowId}/remove")
    public String removePrerequisite(@PathVariable Long id, @PathVariable Long rowId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            academics.removePrerequisite(rowId);
            return "Prerequisite removed.";
        });
        return "redirect:/admin/academics/courses/" + id;
    }
}
