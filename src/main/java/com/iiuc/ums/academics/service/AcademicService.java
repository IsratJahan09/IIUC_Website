package com.iiuc.ums.academics.service;

import com.iiuc.ums.academics.dto.CourseForm;
import com.iiuc.ums.academics.dto.DepartmentForm;
import com.iiuc.ums.academics.dto.ProgramForm;
import com.iiuc.ums.academics.dto.SemesterForm;
import com.iiuc.ums.academics.entity.Course;
import com.iiuc.ums.academics.entity.CoursePrerequisite;
import com.iiuc.ums.academics.entity.Department;
import com.iiuc.ums.academics.entity.Program;
import com.iiuc.ums.academics.entity.ProgramCourse;
import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.academics.repository.CoursePrerequisiteRepository;
import com.iiuc.ums.academics.repository.CourseRepository;
import com.iiuc.ums.academics.repository.DepartmentRepository;
import com.iiuc.ums.academics.repository.ProgramCourseRepository;
import com.iiuc.ums.academics.repository.ProgramRepository;
import com.iiuc.ums.academics.repository.SemesterRepository;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Departments, programs, semesters, courses, prerequisites and program curricula (admin only).
 * All checks happen here, so every caller gets the same rules.
 */
@Service
@Transactional(readOnly = true)
public class AcademicService {

    private final DepartmentRepository departments;
    private final ProgramRepository programs;
    private final SemesterRepository semesters;
    private final CourseRepository courses;
    private final CoursePrerequisiteRepository prerequisites;
    private final ProgramCourseRepository programCourses;
    private final AuditService audit;

    public AcademicService(DepartmentRepository departments, ProgramRepository programs, SemesterRepository semesters,
                           CourseRepository courses, CoursePrerequisiteRepository prerequisites,
                           ProgramCourseRepository programCourses, AuditService audit) {
        this.departments = departments;
        this.programs = programs;
        this.semesters = semesters;
        this.courses = courses;
        this.prerequisites = prerequisites;
        this.programCourses = programCourses;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ departments

    public List<Department> departments() {
        return departments.findAllByOrderByCodeAsc();
    }

    public Department department(Long id) {
        return departments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Department not found"));
    }

    @Transactional
    public Department saveDepartment(Long id, DepartmentForm form) {
        String code = form.getCode().trim().toUpperCase(Locale.ROOT);
        Department d = id == null ? new Department() : department(id);
        if ((id == null || !code.equalsIgnoreCase(d.getCode())) && departments.existsByCodeIgnoreCase(code)) {
            throw new BusinessException("A department with code " + code + " already exists.");
        }
        d.setCode(code);
        d.setName(form.getName().trim());
        d.setFaculty(blankToNull(form.getFaculty()));
        Department saved = departments.save(d);
        audit.record(id == null ? "CREATE_DEPARTMENT" : "UPDATE_DEPARTMENT", "DEPARTMENT", saved.getId(), code);
        return saved;
    }

    // ------------------------------------------------------------------ programs

    public List<Program> programs() {
        return programs.findAllByOrderByCodeAsc();
    }

    public Program program(Long id) {
        return programs.findById(id).orElseThrow(() -> new ResourceNotFoundException("Program not found"));
    }

    @Transactional
    public Program saveProgram(Long id, ProgramForm form) {
        String code = form.getCode().trim().toUpperCase(Locale.ROOT);
        Program p = id == null ? new Program() : program(id);
        if ((id == null || !code.equalsIgnoreCase(p.getCode())) && programs.existsByCodeIgnoreCase(code)) {
            throw new BusinessException("A program with code " + code + " already exists.");
        }
        p.setCode(code);
        p.setName(form.getName().trim());
        p.setDepartment(department(form.getDepartmentId()));
        p.setLevel(form.getLevel());
        p.setTotalCredits(form.getTotalCredits());
        p.setDurationSemesters(form.getDurationSemesters());
        Program saved = programs.save(p);
        audit.record(id == null ? "CREATE_PROGRAM" : "UPDATE_PROGRAM", "PROGRAM", saved.getId(), code);
        return saved;
    }

    public List<ProgramCourse> curriculum(Long programId) {
        return programCourses.findByProgramIdOrderByLevelSemesterAscCourseCodeAsc(programId);
    }

    @Transactional
    public void addCourseToProgram(Long programId, Long courseId, int levelSemester) {
        Program program = program(programId);
        Course course = course(courseId);
        if (levelSemester < 1 || levelSemester > program.getDurationSemesters()) {
            throw new BusinessException("Level must be between 1 and " + program.getDurationSemesters() + ".");
        }
        if (programCourses.existsByProgramIdAndCourseId(programId, courseId)) {
            throw new BusinessException(course.getCode() + " is already in this program.");
        }
        ProgramCourse pc = new ProgramCourse();
        pc.setProgram(program);
        pc.setCourse(course);
        pc.setLevelSemester(levelSemester);
        programCourses.save(pc);
        audit.record("ADD_PROGRAM_COURSE", "PROGRAM", programId, course.getCode() + " at level " + levelSemester);
    }

    @Transactional
    public void removeCourseFromProgram(Long programCourseId) {
        ProgramCourse pc = programCourses.findById(programCourseId)
                .orElseThrow(() -> new ResourceNotFoundException("Not found"));
        programCourses.delete(pc);
        audit.record("REMOVE_PROGRAM_COURSE", "PROGRAM", pc.getProgram().getId(), pc.getCourse().getCode());
    }

    // ------------------------------------------------------------------ semesters

    public List<Semester> semesters() {
        return semesters.findAllByOrderByStartDateDesc();
    }

    public Semester semester(Long id) {
        return semesters.findById(id).orElseThrow(() -> new ResourceNotFoundException("Semester not found"));
    }

    public Optional<Semester> currentSemester() {
        return semesters.findFirstByCurrentTrue();
    }

    @Transactional
    public Semester saveSemester(Long id, SemesterForm f) {
        if (!f.getEndDate().isAfter(f.getStartDate())) {
            throw new BusinessException("The semester must end after it starts.");
        }
        if (f.getEnrollmentEnd().isBefore(f.getEnrollmentStart())) {
            throw new BusinessException("Enrollment must end on or after the day it starts.");
        }
        if (f.getAddDropEnd().isBefore(f.getEnrollmentStart())) {
            throw new BusinessException("The add/drop deadline cannot be before enrollment starts.");
        }
        if (f.getEnrollmentStart().isAfter(f.getEndDate()) || f.getAddDropEnd().isAfter(f.getEndDate())) {
            throw new BusinessException("Enrollment dates must fall before the semester ends.");
        }
        String name = f.getName().trim();
        Semester s = id == null ? new Semester() : semester(id);
        if ((id == null || !name.equalsIgnoreCase(s.getName())) && semesters.existsByNameIgnoreCase(name)) {
            throw new BusinessException("A semester named " + name + " already exists.");
        }
        s.setName(name);
        s.setStartDate(f.getStartDate());
        s.setEndDate(f.getEndDate());
        s.setEnrollmentStart(f.getEnrollmentStart());
        s.setEnrollmentEnd(f.getEnrollmentEnd());
        s.setAddDropEnd(f.getAddDropEnd());
        Semester saved = semesters.save(s);
        audit.record(id == null ? "CREATE_SEMESTER" : "UPDATE_SEMESTER", "SEMESTER", saved.getId(), name);
        return saved;
    }

    /** Exactly one semester is "current": dashboards, registration and timetables use it. */
    @Transactional
    public void makeCurrent(Long semesterId) {
        Semester s = semester(semesterId);
        semesters.clearCurrent();
        s.setCurrent(true);
        audit.record("SET_CURRENT_SEMESTER", "SEMESTER", semesterId, s.getName());
    }

    // ------------------------------------------------------------------ courses

    public Page<Course> searchCourses(Long departmentId, String query, Pageable pageable) {
        String q = query == null || query.isBlank() ? null : "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
        return courses.search(departmentId, q, pageable);
    }

    public List<Course> activeCourses() {
        return courses.findAllByActiveTrueOrderByCodeAsc();
    }

    public Course course(Long id) {
        return courses.findById(id).orElseThrow(() -> new ResourceNotFoundException("Course not found"));
    }

    @Transactional
    public Course saveCourse(Long id, CourseForm f) {
        String code = normalizeCourseCode(f.getCode());
        Course c = id == null ? new Course() : course(id);
        if ((id == null || !code.equalsIgnoreCase(c.getCode())) && courses.existsByCodeIgnoreCase(code)) {
            throw new BusinessException("A course with code " + code + " already exists.");
        }
        c.setCode(code);
        c.setTitle(f.getTitle().trim());
        c.setCredits(f.getCredits());
        c.setCourseType(f.getCourseType());
        c.setDepartment(department(f.getDepartmentId()));
        c.setDescription(blankToNull(f.getDescription()));
        c.setActive(id == null || f.isActive());
        Course saved = courses.save(c);
        audit.record(id == null ? "CREATE_COURSE" : "UPDATE_COURSE", "COURSE", saved.getId(), code);
        return saved;
    }

    public List<CoursePrerequisite> prerequisitesOf(Long courseId) {
        return prerequisites.findByCourseId(courseId);
    }

    @Transactional
    public void addPrerequisite(Long courseId, Long prerequisiteId) {
        if (courseId.equals(prerequisiteId)) {
            throw new BusinessException("A course cannot be its own prerequisite.");
        }
        Course course = course(courseId);
        Course required = course(prerequisiteId);
        if (prerequisites.existsByCourseIdAndPrerequisiteId(courseId, prerequisiteId)) {
            throw new BusinessException(required.getCode() + " is already a prerequisite.");
        }
        if (dependsOn(prerequisiteId, courseId, new HashSet<>())) {
            throw new BusinessException("That would create a circular prerequisite chain.");
        }
        CoursePrerequisite cp = new CoursePrerequisite();
        cp.setCourse(course);
        cp.setPrerequisite(required);
        prerequisites.save(cp);
        audit.record("ADD_PREREQUISITE", "COURSE", courseId, required.getCode());
    }

    @Transactional
    public void removePrerequisite(Long prerequisiteRowId) {
        CoursePrerequisite cp = prerequisites.findById(prerequisiteRowId)
                .orElseThrow(() -> new ResourceNotFoundException("Not found"));
        prerequisites.delete(cp);
        audit.record("REMOVE_PREREQUISITE", "COURSE", cp.getCourse().getId(), cp.getPrerequisite().getCode());
    }

    /** True if {@code courseId} (directly or indirectly) requires {@code target}. */
    private boolean dependsOn(Long courseId, Long target, Set<Long> seen) {
        if (!seen.add(courseId)) {
            return false;
        }
        for (CoursePrerequisite cp : prerequisites.findByCourseId(courseId)) {
            Long next = cp.getPrerequisite().getId();
            if (next.equals(target) || dependsOn(next, target, seen)) {
                return true;
            }
        }
        return false;
    }

    static String normalizeCourseCode(String raw) {
        String c = raw.trim().toUpperCase(Locale.ROOT).replace(" ", "");
        return c.matches("^[A-Z]{2,6}\\d.*") ? c.replaceFirst("^([A-Z]{2,6})(\\d)", "$1-$2") : c;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
