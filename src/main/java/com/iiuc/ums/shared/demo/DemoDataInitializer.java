package com.iiuc.ums.shared.demo;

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
import com.iiuc.ums.academics.repository.DepartmentRepository;
import com.iiuc.ums.academics.service.AcademicService;
import com.iiuc.ums.communication.dto.CalendarForm;
import com.iiuc.ums.communication.dto.NoticeForm;
import com.iiuc.ums.communication.entity.NoticeAudience;
import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.coursework.dto.AssignmentForm;
import com.iiuc.ums.coursework.dto.MaterialForm;
import com.iiuc.ums.coursework.entity.MaterialKind;
import com.iiuc.ums.coursework.service.CourseworkService;
import com.iiuc.ums.enrollment.dto.OfferingForm;
import com.iiuc.ums.enrollment.dto.ScheduleForm;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.service.EnrollmentService;
import com.iiuc.ums.enrollment.service.OfferingService;
import com.iiuc.ums.finance.dto.FeeForm;
import com.iiuc.ums.finance.entity.FeeType;
import com.iiuc.ums.finance.service.FinanceService;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.identity.service.StudentIdGenerator;
import com.iiuc.ums.people.entity.StudentProfile;
import com.iiuc.ums.people.repository.StudentProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Loads a small, realistic demo university when the application runs with the {@code demo} profile
 * and the database has no departments yet. It never runs in production by accident:
 * <ul>
 *   <li>only with {@code SPRING_PROFILES_ACTIVE=demo};</li>
 *   <li>the demo password comes from the {@code UMS_DEMO_PASSWORD} environment variable (nothing is hard-coded)
 *       and must be at least 10 characters with upper-case, lower-case and a digit;</li>
 *   <li>it does nothing if any department already exists.</li>
 * </ul>
 * Demo accounts use the reserved example domain {@code demo.iiuc.test}, so no real mailbox receives email.
 */
@Component
@Profile("demo")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);
    static final String DOMAIN = "@demo.iiuc.test";

    private final Environment environment;
    private final DepartmentRepository departments;
    private final UserRepository users;
    private final StudentProfileRepository profiles;
    private final PasswordEncoder encoder;
    private final StudentIdGenerator studentIds;
    private final AcademicService academics;
    private final OfferingService offerings;
    private final EnrollmentService enrollments;
    private final CourseworkService coursework;
    private final FinanceService finance;
    private final CommunicationService communication;
    private final Clock clock;

    public DemoDataInitializer(Environment environment, DepartmentRepository departments, UserRepository users,
                               StudentProfileRepository profiles, PasswordEncoder encoder, StudentIdGenerator studentIds,
                               AcademicService academics, OfferingService offerings, EnrollmentService enrollments,
                               CourseworkService coursework, FinanceService finance, CommunicationService communication,
                               Clock clock) {
        this.environment = environment;
        this.departments = departments;
        this.users = users;
        this.profiles = profiles;
        this.encoder = encoder;
        this.studentIds = studentIds;
        this.academics = academics;
        this.offerings = offerings;
        this.enrollments = enrollments;
        this.coursework = coursework;
        this.finance = finance;
        this.communication = communication;
        this.clock = clock;
    }

    /** One transaction: either the whole demo university is created or nothing is. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (departments.count() > 0) {
            log.info("Demo data: database already has data, nothing loaded.");
            return;
        }
        String password = environment.getProperty("UMS_DEMO_PASSWORD");
        if (!isStrong(password)) {
            log.warn("Demo data NOT loaded: set UMS_DEMO_PASSWORD (10+ characters with upper-case, lower-case and a digit).");
            return;
        }
        String hash = encoder.encode(password);
        LocalDate today = LocalDate.now(clock);

        // ---- people
        User admin = user("Demo Administrator", "admin", Role.ADMIN, hash, null);
        User staff = user("Nusrat Jahan", "accounts", Role.STAFF, hash, "Accounts Officer");

        // ---- academic structure
        Department cse = academics.saveDepartment(null, dept("CSE", "Computer Science and Engineering", "Science and Engineering"));
        Department eee = academics.saveDepartment(null, dept("EEE", "Electrical and Electronic Engineering", "Science and Engineering"));
        academics.saveDepartment(null, dept("BBA", "Business Administration", "Business Studies"));
        Program bsc = academics.saveProgram(null, program("BSC-CSE", "BSc in Computer Science and Engineering", cse.getId(), "160", 8));
        academics.saveProgram(null, program("BSC-EEE", "BSc in Electrical and Electronic Engineering", eee.getId(), "160", 8));

        User t1 = user("Dr. Mohammad Rahman", "rahman", Role.INSTRUCTOR, hash, "Associate Professor");
        User t2 = user("Farhana Akter", "farhana", Role.INSTRUCTOR, hash, "Lecturer");
        t1.setDepartment(cse);
        t2.setDepartment(cse);
        users.save(t1);
        users.save(t2);

        Course c1 = course("CSE-1101", "Structured Programming Language", "3", CourseType.THEORY, cse);
        Course c2 = course("CSE-1102", "Structured Programming Language Lab", "1.5", CourseType.LAB, cse);
        Course c3 = course("MATH-1101", "Differential and Integral Calculus", "3", CourseType.THEORY, cse);
        Course c4 = course("ENG-1101", "English Language Skills", "2", CourseType.THEORY, cse);
        Course c5 = course("CSE-1201", "Data Structures", "3", CourseType.THEORY, cse);
        academics.addCourseToProgram(bsc.getId(), c1.getId(), 1);
        academics.addCourseToProgram(bsc.getId(), c2.getId(), 1);
        academics.addCourseToProgram(bsc.getId(), c3.getId(), 1);
        academics.addCourseToProgram(bsc.getId(), c4.getId(), 1);
        academics.addCourseToProgram(bsc.getId(), c5.getId(), 2);
        academics.addPrerequisite(c5.getId(), c1.getId());

        // Registration window is open today so the whole flow can be tried immediately.
        SemesterForm sf = new SemesterForm();
        sf.setName("Autumn " + today.getYear());
        sf.setStartDate(today.minusDays(20));
        sf.setEndDate(today.plusDays(100));
        sf.setEnrollmentStart(today.minusDays(30));
        sf.setEnrollmentEnd(today.plusDays(20));
        sf.setAddDropEnd(today.plusDays(20));
        Semester semester = academics.saveSemester(null, sf);
        academics.makeCurrent(semester.getId());

        CourseOffering o1 = offer(c1, semester, t1, "A", "R-301");
        CourseOffering o2 = offer(c2, semester, t1, "A", "Lab-2");
        CourseOffering o3 = offer(c3, semester, t2, "A", "R-204");
        CourseOffering o4 = offer(c4, semester, t2, "A", "R-105");
        schedule(o1, DayOfWeek.SATURDAY, "08:30", "10:00");
        schedule(o1, DayOfWeek.MONDAY, "08:30", "10:00");
        schedule(o2, DayOfWeek.TUESDAY, "11:30", "14:00");
        schedule(o3, DayOfWeek.SUNDAY, "10:00", "11:30");
        schedule(o3, DayOfWeek.WEDNESDAY, "10:00", "11:30");
        schedule(o4, DayOfWeek.THURSDAY, "08:30", "10:00");

        // ---- students, registered in the semester (the student <-> teacher link)
        String[][] studentNames = {{"Abdullah Al Mamun", "mamun"}, {"Sadia Islam", "sadia"}, {"Tanvir Hossain", "tanvir"}};
        for (String[] s : studentNames) {
            User st = user(s[0], s[1], Role.STUDENT, hash, null);
            st.setDepartment(cse);
            st.assignStudentId(studentIds.nextId());
            users.save(st);
            StudentProfile p = new StudentProfile();
            p.setUser(st);
            p.setProgram(bsc);
            p.setAdmissionDate(today.minusDays(40));
            profiles.save(p);
            for (CourseOffering o : List.of(o1, o2, o3, o4)) {
                enrollments.enroll(st.getId(), o.getId());
            }
        }

        // ---- what teachers post reaches the enrolled students
        MaterialForm welcome = new MaterialForm();
        welcome.setKind(MaterialKind.ANNOUNCEMENT);
        welcome.setTitle("Welcome to CSE-1101");
        welcome.setBody("Assalamu Alaikum. Classes follow the routine in the portal. Bring your laptop to every lab.");
        coursework.postMaterial(t1.getId(), o1.getId(), welcome, null);
        AssignmentForm af = new AssignmentForm();
        af.setTitle("Assignment 1: Loops and functions");
        af.setDescription("Write C programs for the five exercises discussed in class. Submit one PDF with code and output.");
        af.setDueAt(LocalDateTime.now(clock).plusDays(7).withHour(23).withMinute(59).withSecond(0).withNano(0));
        af.setMaxMarks(BigDecimal.TEN);
        af.setAllowLate(true);
        coursework.saveAssignment(t1.getId(), o1.getId(), null, af, null);

        // ---- finance
        fee(bsc, FeeType.TUITION_PER_CREDIT, "Tuition (per credit)", "2750");
        fee(bsc, FeeType.LAB_PER_COURSE, "Laboratory fee (per lab course)", "1500");
        fee(bsc, FeeType.SEMESTER_FEE, "Semester fee", "6000");
        fee(bsc, FeeType.ADMISSION, "Admission fee", "15000");
        finance.generateInvoices(semester.getId());

        // ---- notices and calendar
        notice("Course registration is open", "Academic", NoticeAudience.PUBLIC,
                "Registration for " + semester.getName() + " is open until " + sf.getEnrollmentEnd() + ". Clear previous dues first.", admin);
        notice("Mid-term examination routine", "Examination", NoticeAudience.STUDENT,
                "The mid-term routine will be published two weeks before the examinations.", admin);
        event("Classes start", sf.getStartDate(), "Classes");
        event("Last day of add/drop", sf.getAddDropEnd(), "Registration");
        event("Mid-term examinations", today.plusDays(35), "Examination");

        log.info("Demo data loaded: {} (admin), {} (staff), {} / {} (teachers), {} {} {} (students). "
                        + "All use the password from UMS_DEMO_PASSWORD.",
                admin.getEmail(), staff.getEmail(), t1.getEmail(), t2.getEmail(),
                "mamun" + DOMAIN, "sadia" + DOMAIN, "tanvir" + DOMAIN);
    }

    static boolean isStrong(String password) {
        return password != null && password.length() >= 10 && password.length() <= 64
                && password.chars().anyMatch(Character::isUpperCase)
                && password.chars().anyMatch(Character::isLowerCase)
                && password.chars().anyMatch(Character::isDigit);
    }

    private User user(String name, String local, Role role, String hash, String designation) {
        User u = new User(name, local + DOMAIN, hash, null, role, AccountStatus.ACTIVE);
        u.setEmailVerified(true);
        if (designation != null) {
            u.setDesignation(designation);
        }
        return users.save(u);
    }

    private static DepartmentForm dept(String code, String name, String faculty) {
        DepartmentForm f = new DepartmentForm();
        f.setCode(code);
        f.setName(name);
        f.setFaculty(faculty);
        return f;
    }

    private static ProgramForm program(String code, String name, Long departmentId, String credits, int semesters) {
        ProgramForm f = new ProgramForm();
        f.setCode(code);
        f.setName(name);
        f.setDepartmentId(departmentId);
        f.setLevel(ProgramLevel.UNDERGRADUATE);
        f.setTotalCredits(new BigDecimal(credits));
        f.setDurationSemesters(semesters);
        return f;
    }

    private Course course(String code, String title, String credits, CourseType type, Department d) {
        CourseForm f = new CourseForm();
        f.setCode(code);
        f.setTitle(title);
        f.setCredits(new BigDecimal(credits));
        f.setCourseType(type);
        f.setDepartmentId(d.getId());
        f.setActive(true);
        return academics.saveCourse(null, f);
    }

    private CourseOffering offer(Course c, Semester s, User teacher, String section, String room) {
        OfferingForm f = new OfferingForm();
        f.setCourseId(c.getId());
        f.setSemesterId(s.getId());
        f.setSection(section);
        f.setInstructorId(teacher.getId());
        f.setCapacity(40);
        f.setRoom(room);
        return offerings.save(null, f);
    }

    private void schedule(CourseOffering o, DayOfWeek day, String start, String end) {
        ScheduleForm f = new ScheduleForm();
        f.setDayOfWeek(day);
        f.setStartTime(LocalTime.parse(start));
        f.setEndTime(LocalTime.parse(end));
        f.setRoom(o.getRoom());
        offerings.addSchedule(o.getId(), f);
    }

    private void fee(Program p, FeeType type, String label, String amount) {
        FeeForm f = new FeeForm();
        f.setProgramId(p.getId());
        f.setFeeType(type);
        f.setLabel(label);
        f.setAmount(new BigDecimal(amount));
        finance.saveFee(f);
    }

    private void notice(String title, String category, NoticeAudience audience, String body, User admin) {
        NoticeForm f = new NoticeForm();
        f.setTitle(title);
        f.setCategory(category);
        f.setAudience(audience);
        f.setBody(body);
        f.setPublished(true);
        communication.saveNotice(null, f, admin.getId());
    }

    private void event(String title, LocalDate date, String category) {
        CalendarForm f = new CalendarForm();
        f.setTitle(title);
        f.setStartDate(date);
        f.setEndDate(date);
        f.setCategory(category);
        communication.saveEvent(null, f);
    }
}
