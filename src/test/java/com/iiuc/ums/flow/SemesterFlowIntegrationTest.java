package com.iiuc.ums.flow;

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
import com.iiuc.ums.communication.repository.NotificationRepository;
import com.iiuc.ums.enrollment.dto.OfferingForm;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.repository.EnrollmentRepository;
import com.iiuc.ums.enrollment.service.OfferingService;
import com.iiuc.ums.finance.dto.FeeForm;
import com.iiuc.ums.finance.entity.FeeType;
import com.iiuc.ums.finance.entity.Invoice;
import com.iiuc.ums.finance.entity.InvoiceStatus;
import com.iiuc.ums.finance.entity.Payment;
import com.iiuc.ums.finance.entity.PaymentStatus;
import com.iiuc.ums.finance.repository.InvoiceRepository;
import com.iiuc.ums.finance.repository.PaymentRepository;
import com.iiuc.ums.finance.service.FinanceService;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.people.entity.StudentProfile;
import com.iiuc.ums.people.repository.StudentProfileRepository;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.support.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The student <-> teacher connection, semester-wise, through the real web layer:
 * admin sets up a semester and assigns a teacher to a section, the student registers,
 * everything the teacher posts reaches only the students of that section, marks become a
 * published grade, and fees are paid through manual verification.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SemesterFlowIntegrationTest {

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private StudentProfileRepository profiles;
    @Autowired private AcademicService academics;
    @Autowired private OfferingService offerings;
    @Autowired private FinanceService finance;
    @Autowired private EnrollmentRepository enrollments;
    @Autowired private NotificationRepository notifications;
    @Autowired private InvoiceRepository invoices;
    @Autowired private PaymentRepository payments;

    private User admin;
    private User teacher;
    private User otherTeacher;
    private User student;
    private User outsider;
    private Program program;
    private Semester semester;
    private CourseOffering section;

    @BeforeEach
    void setUp() {
        TestDatabase.clean(jdbc);
        admin = person("Admin", "admin@iiuc.ac.bd", Role.ADMIN);
        teacher = person("Dr. Rahman", "rahman@iiuc.ac.bd", Role.INSTRUCTOR);
        otherTeacher = person("Ms. Akter", "akter@iiuc.ac.bd", Role.INSTRUCTOR);

        DepartmentForm df = new DepartmentForm();
        df.setCode("CSE");
        df.setName("Computer Science and Engineering");
        df.setFaculty("Science and Engineering");
        Department cse = academics.saveDepartment(null, df);
        ProgramForm pf = new ProgramForm();
        pf.setCode("BSC-CSE");
        pf.setName("BSc in CSE");
        pf.setDepartmentId(cse.getId());
        pf.setLevel(ProgramLevel.UNDERGRADUATE);
        pf.setTotalCredits(new BigDecimal("160"));
        pf.setDurationSemesters(8);
        program = academics.saveProgram(null, pf);
        CourseForm cf = new CourseForm();
        cf.setCode("CSE-1101");
        cf.setTitle("Structured Programming");
        cf.setCredits(new BigDecimal("3"));
        cf.setCourseType(CourseType.THEORY);
        cf.setDepartmentId(cse.getId());
        cf.setActive(true);
        Course course = academics.saveCourse(null, cf);
        academics.addCourseToProgram(program.getId(), course.getId(), 1);

        LocalDate today = LocalDate.now();
        SemesterForm sf = new SemesterForm();
        sf.setName("Autumn Test");
        sf.setStartDate(today.minusDays(5));
        sf.setEndDate(today.plusDays(100));
        sf.setEnrollmentStart(today.minusDays(10));
        sf.setEnrollmentEnd(today.plusDays(10));
        sf.setAddDropEnd(today.plusDays(10));
        semester = academics.saveSemester(null, sf);
        academics.makeCurrent(semester.getId());

        OfferingForm of = new OfferingForm();
        of.setCourseId(course.getId());
        of.setSemesterId(semester.getId());
        of.setSection("A");
        of.setInstructorId(teacher.getId());
        of.setCapacity(30);
        section = offerings.save(null, of);

        student = studentOf("Sadia Islam", "sadia@iiuc.ac.bd", "S2600001");
        outsider = studentOf("Tanvir Hossain", "tanvir@iiuc.ac.bd", "S2600002");

        FeeForm fee = new FeeForm();
        fee.setProgramId(program.getId());
        fee.setFeeType(FeeType.TUITION_PER_CREDIT);
        fee.setLabel("Tuition (per credit)");
        fee.setAmount(new BigDecimal("2000"));
        finance.saveFee(fee);
    }

    private User person(String name, String email, Role role) {
        User u = new User(name, email, "$2a$12$notusedinthistestnotusedinthistestnotusedinthistes", null, role, AccountStatus.ACTIVE);
        u.setEmailVerified(true);
        return users.saveAndFlush(u);
    }

    private User studentOf(String name, String email, String id) {
        User u = new User(name, email, "$2a$12$notusedinthistestnotusedinthistestnotusedinthistes", null, Role.STUDENT, AccountStatus.ACTIVE);
        u.setEmailVerified(true);
        u.assignStudentId(id);
        u = users.saveAndFlush(u);
        StudentProfile p = new StudentProfile();
        p.setUser(u);
        p.setProgram(program);
        profiles.saveAndFlush(p);
        return u;
    }

    private static UserPrincipal as(User u) {
        return UserPrincipal.from(u);
    }

    @Test
    void teacherPostsReachOnlyTheStudentsOfTheirSection() throws Exception {
        // the student registers for the teacher's section
        mvc.perform(post("/student/registration/{id}/enroll", section.getId()).with(user(as(student))).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        assertThat(enrollments.findByStudentIdAndOfferingId(student.getId(), section.getId())).isPresent();

        // the teacher sees the student in the class list
        mvc.perform(get("/instructor/courses/{id}", section.getId()).with(user(as(teacher))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("S2600001")));

        // the teacher posts an announcement: enrolled student is notified and sees it, the outsider is not
        long before = notifications.countByUserIdAndReadAtIsNull(student.getId());
        mvc.perform(multipart("/instructor/courses/{id}/materials", section.getId()).with(user(as(teacher))).with(csrf())
                        .param("kind", "ANNOUNCEMENT").param("title", "Quiz on Sunday").param("body", "Chapters 1-3."))
                .andExpect(flash().attributeExists("successMessage"));
        assertThat(notifications.countByUserIdAndReadAtIsNull(student.getId())).isEqualTo(before + 1);
        assertThat(notifications.countByUserIdAndReadAtIsNull(outsider.getId())).isZero();
        mvc.perform(get("/student/courses/{id}", section.getId()).with(user(as(student))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Quiz on Sunday")));

        // nobody else can open the course
        mvc.perform(get("/student/courses/{id}", section.getId()).with(user(as(outsider)))).andExpect(status().isNotFound());
        mvc.perform(get("/instructor/courses/{id}", section.getId()).with(user(as(otherTeacher)))).andExpect(status().isNotFound());
        mvc.perform(get("/instructor/courses/{id}", section.getId()).with(user(as(student)))).andExpect(status().isForbidden());
    }

    @Test
    void marksBecomeAPublishedGradeOnlyAfterTheAdminPublishes() throws Exception {
        mvc.perform(post("/student/registration/{id}/enroll", section.getId()).with(user(as(student))).with(csrf()));
        Long enrollmentId = enrollments.findByStudentIdAndOfferingId(student.getId(), section.getId()).orElseThrow().getId();

        mvc.perform(post("/instructor/courses/{id}/marks", section.getId()).with(user(as(teacher))).with(csrf())
                        .param("att_" + enrollmentId, "9").param("ct_" + enrollmentId, "18")
                        .param("mid_" + enrollmentId, "25").param("fin_" + enrollmentId, "33"))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post("/instructor/courses/{id}/marks/submit", section.getId()).with(user(as(teacher))).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));

        // submitted but not published: the student does not see the grade yet
        mvc.perform(get("/student/results").with(user(as(student))))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("CSE-1101"))));

        mvc.perform(post("/admin/results/{id}/publish", section.getId()).with(user(as(admin))).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        // 9 + 18 + 25 + 33 = 85 -> A+ (4.00)
        mvc.perform(get("/student/results").with(user(as(student))))
                .andExpect(content().string(containsString("CSE-1101")))
                .andExpect(content().string(containsString("A+")))
                .andExpect(content().string(containsString("4.00")));
    }

    @Test
    void marksOutOfRangeAreRefused() throws Exception {
        mvc.perform(post("/student/registration/{id}/enroll", section.getId()).with(user(as(student))).with(csrf()));
        Long enrollmentId = enrollments.findByStudentIdAndOfferingId(student.getId(), section.getId()).orElseThrow().getId();
        mvc.perform(post("/instructor/courses/{id}/marks", section.getId()).with(user(as(teacher))).with(csrf())
                        .param("mid_" + enrollmentId, "45"))
                .andExpect(flash().attributeExists("errorMessage"));
    }

    @Test
    void paymentIsCountedOnlyAfterStaffVerification() throws Exception {
        mvc.perform(post("/student/registration/{id}/enroll", section.getId()).with(user(as(student))).with(csrf()));
        finance.generateInvoices(semester.getId());
        Invoice invoice = invoices.findAll().stream().filter(i -> i.getStudent().getId().equals(student.getId()))
                .findFirst().orElseThrow();
        assertThat(invoice.getPayable()).isEqualByComparingTo("6000.00"); // 3 credits x 2000

        mvc.perform(post("/student/fees/pay").with(user(as(student))).with(csrf())
                        .param("invoiceId", invoice.getId().toString()).param("amount", "6000")
                        .param("method", "BKASH").param("transactionRef", "8N7A6B5C4D"))
                .andExpect(flash().attributeExists("successMessage"));
        Invoice afterSubmit = invoices.findById(invoice.getId()).orElseThrow();
        assertThat(afterSubmit.getPaid()).isEqualByComparingTo("0");

        // the same transaction ID cannot be reported twice
        mvc.perform(post("/student/fees/pay").with(user(as(student))).with(csrf())
                        .param("invoiceId", invoice.getId().toString()).param("amount", "100")
                        .param("method", "BKASH").param("transactionRef", "8N7A6B5C4D"))
                .andExpect(status().isOk());
        assertThat(payments.count()).isEqualTo(1);

        // another student cannot see the invoice
        mvc.perform(get("/student/fees/invoices/{id}", invoice.getId()).with(user(as(outsider)))).andExpect(status().isNotFound());
        // students cannot verify payments
        Payment pending = payments.findAll().get(0);
        mvc.perform(post("/office/payments/{id}/verify", pending.getId()).with(user(as(student))).with(csrf()))
                .andExpect(status().isForbidden());

        User staff = person("Accounts", "accounts@iiuc.ac.bd", Role.STAFF);
        mvc.perform(post("/office/payments/{id}/verify", pending.getId()).with(user(as(staff))).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        Payment verified = payments.findById(pending.getId()).orElseThrow();
        assertThat(verified.getStatus()).isEqualTo(PaymentStatus.VERIFIED);
        assertThat(verified.getReceiptNo()).startsWith("RCPT-");
        Invoice paid = invoices.findById(invoice.getId()).orElseThrow();
        assertThat(paid.getStatus()).isEqualTo(InvoiceStatus.PAID);
        mvc.perform(get("/student/fees/receipts/{id}", verified.getId()).with(user(as(student))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("8N7A6B5C4D")));
    }

    @Test
    void everyPortalPageRendersForItsRole() throws Exception {
        mvc.perform(post("/student/registration/{id}/enroll", section.getId()).with(user(as(student))).with(csrf()));
        for (String path : new String[]{"/student/dashboard", "/student/registration", "/student/courses", "/student/timetable",
                "/student/attendance", "/student/results", "/student/transcript", "/student/fees", "/student/profile",
                "/notifications", "/notices", "/calendar", "/directory", "/support", "/account"}) {
            mvc.perform(get(path).with(user(as(student)))).andExpect(status().isOk());
        }
        for (String path : new String[]{"/instructor/dashboard", "/instructor/courses", "/instructor/timetable",
                "/instructor/courses/" + section.getId() + "/marks", "/instructor/courses/" + section.getId() + "/attendance/new",
                "/instructor/courses/" + section.getId() + "/assignments/new"}) {
            mvc.perform(get(path).with(user(as(teacher)))).andExpect(status().isOk());
        }
        for (String path : new String[]{"/admin/dashboard", "/admin/academics/departments", "/admin/academics/programs",
                "/admin/academics/programs/" + program.getId() + "/curriculum", "/admin/academics/semesters",
                "/admin/academics/courses", "/admin/academics/courses/new", "/admin/offerings", "/admin/offerings/new",
                "/admin/offerings/" + section.getId(), "/admin/timetable", "/admin/results", "/admin/results/" + section.getId(),
                "/admin/notices", "/admin/calendar", "/admin/settings", "/admin/audit", "/admin/users/new",
                "/office/students", "/office/fees", "/office/invoices", "/office/payments", "/office/reports",
                "/office/reports?type=enrollment&semesterId=" + semester.getId(), "/office/messages"}) {
            mvc.perform(get(path).with(user(as(admin)))).andExpect(status().isOk());
        }
        User staff = person("Office", "office@iiuc.ac.bd", Role.STAFF);
        mvc.perform(get("/staff/dashboard").with(user(as(staff)))).andExpect(status().isOk());
        mvc.perform(get("/office/payments").with(user(as(staff)))).andExpect(status().isOk());
        mvc.perform(get("/admin/settings").with(user(as(staff)))).andExpect(status().isForbidden());
    }
}
