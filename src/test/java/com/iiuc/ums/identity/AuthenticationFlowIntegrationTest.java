package com.iiuc.ums.identity;

import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.shared.security.SecurityConfig;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.support.TestDatabase;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Every Phase 2 workflow end to end: real security filter chain, real Flyway schema (H2 in MySQL mode).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthenticationFlowIntegrationTest {

    static final String PASSWORD = "Secret123";
    static final String SETUP_TOKEN = "test-setup-token-0123456789-abcdef"; // from application-test.yml

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void cleanDatabase() {
        TestDatabase.clean(jdbc);
    }

    // ------------------------------------------------------------------ helpers

    private User saveUser(String email, Role role, AccountStatus status) {
        User u = new User("Test " + role.getDisplayName(), email, passwordEncoder.encode(PASSWORD), null, role, status);
        u.setEmailVerified(true);
        return userRepository.saveAndFlush(u);
    }

    /** Self-registered accounts must confirm their email (Phase 3); tests that are not about that skip it. */
    private void markEmailVerified(String email) {
        jdbc.update("UPDATE users SET email_verified = TRUE WHERE email = ?", email);
    }

    private UserPrincipal admin() {
        return UserPrincipal.from(saveUser("admin@iiuc.ac.bd", Role.ADMIN, AccountStatus.ACTIVE));
    }

    private void registerStudent(String email) throws Exception {
        mockMvc.perform(post("/register/student").with(csrf())
                        .param("fullName", "New Student")
                        .param("email", email)
                        .param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD))
                .andExpect(redirectedUrl("/register/submitted"));
    }

    private void registerEmployee(String path, String email, String employeeId) throws Exception {
        mockMvc.perform(post(path).with(csrf())
                        .param("fullName", "New Employee")
                        .param("email", email)
                        .param("employeeId", employeeId)
                        .param("designation", "Lecturer")
                        .param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD))
                .andExpect(redirectedUrl("/register/submitted"));
    }

    private static String expectedStudentId(int number) {
        return "S" + String.format("%02d%05d", LocalDate.now().getYear() % 100, number);
    }

    // ------------------------------------------------------------------ registration

    @Test
    void studentRegistrationWaitsForApprovalWithoutStudentId() throws Exception {
        registerStudent("New.Student@IIUC.ac.bd");

        User saved = userRepository.findByEmail("new.student@iiuc.ac.bd").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
        assertThat(saved.getStatus()).isEqualTo(AccountStatus.PENDING_APPROVAL);
        assertThat(saved.getStudentId()).isNull();
        assertThat(saved.getPasswordHash()).isNotEqualTo(PASSWORD).startsWith("$2");
    }

    @Test
    void registrationIgnoresAnyRoleParameter() throws Exception {
        mockMvc.perform(post("/register/student").with(csrf())
                        .param("fullName", "Sneaky User")
                        .param("email", "sneaky@iiuc.ac.bd")
                        .param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD)
                        .param("role", "ADMIN")
                        .param("status", "ACTIVE"))
                .andExpect(redirectedUrl("/register/submitted"));

        User saved = userRepository.findByEmail("sneaky@iiuc.ac.bd").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.STUDENT);
        assertThat(saved.getStatus()).isEqualTo(AccountStatus.PENDING_APPROVAL);
    }

    @Test
    void instructorAndStaffRegistrationsArePending() throws Exception {
        registerEmployee("/register/instructor", "teacher@iiuc.ac.bd", "emp-101");
        registerEmployee("/register/staff", "officer@iiuc.ac.bd", "EMP-202");

        User instructor = userRepository.findByEmail("teacher@iiuc.ac.bd").orElseThrow();
        assertThat(instructor.getRole()).isEqualTo(Role.INSTRUCTOR);
        assertThat(instructor.getStatus()).isEqualTo(AccountStatus.PENDING_APPROVAL);
        assertThat(instructor.getEmployeeId()).isEqualTo("EMP-101");

        User staff = userRepository.findByEmail("officer@iiuc.ac.bd").orElseThrow();
        assertThat(staff.getRole()).isEqualTo(Role.STAFF);
        assertThat(staff.getStatus()).isEqualTo(AccountStatus.PENDING_APPROVAL);
    }

    @Test
    void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
        saveUser("taken@iiuc.ac.bd", Role.STUDENT, AccountStatus.ACTIVE);

        mockMvc.perform(post("/register/student").with(csrf())
                        .param("fullName", "Another Person")
                        .param("email", "TAKEN@iiuc.ac.bd")
                        .param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(view().name("auth/register-student"))
                .andExpect(model().attributeHasFieldErrors("form", "email"));
    }

    @Test
    void duplicateEmployeeIdIsRejected() throws Exception {
        registerEmployee("/register/instructor", "first@iiuc.ac.bd", "EMP-300");

        mockMvc.perform(post("/register/staff").with(csrf())
                        .param("fullName", "Second Person")
                        .param("email", "second@iiuc.ac.bd")
                        .param("employeeId", "emp-300")
                        .param("designation", "Officer")
                        .param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "employeeId"));
    }

    @Test
    void invalidRegistrationShowsFieldErrors() throws Exception {
        mockMvc.perform(post("/register/student").with(csrf())
                        .param("fullName", "")
                        .param("email", "not-an-email")
                        .param("password", "weak")
                        .param("confirmPassword", "different"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("form", "fullName", "email", "password", "confirmPassword"));
        assertThat(userRepository.count()).isZero();
    }

    @Test
    void registrationWithoutCsrfTokenIsRefused() throws Exception {
        mockMvc.perform(post("/register/student")
                        .param("fullName", "No Token")
                        .param("email", "notoken@iiuc.ac.bd")
                        .param("password", PASSWORD)
                        .param("confirmPassword", PASSWORD))
                .andExpect(status().isForbidden());
        assertThat(userRepository.count()).isZero();
    }

    // ------------------------------------------------------------------ approval workflow

    @Test
    void pendingAccountCannotSignInUntilApproved() throws Exception {
        registerStudent("waiting@iiuc.ac.bd");

        mockMvc.perform(formLogin("/login").userParameter("email").user("waiting@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/login?unverified"));

        UserPrincipal admin = admin();
        Long id = userRepository.findByEmail("waiting@iiuc.ac.bd").orElseThrow().getId();
        mockMvc.perform(post("/admin/users/{id}/approve", id).with(user(admin)).with(csrf()))
                .andExpect(redirectedUrl("/admin/users/" + id));

        User approved = userRepository.findById(id).orElseThrow();
        assertThat(approved.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(approved.isEmailVerified()).isTrue();
        assertThat(approved.getStudentId()).isEqualTo(expectedStudentId(1));

        mockMvc.perform(formLogin("/login").userParameter("email").user("waiting@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/student/dashboard"));
    }

    @Test
    void adminCanCreateStudentWithoutProgramWhenMailIsUnavailable() throws Exception {
        UserPrincipal admin = admin();
        mockMvc.perform(post("/admin/users/new").with(user(admin)).with(csrf())
                        .param("role", "STUDENT")
                        .param("fullName", "Admin Added Student")
                        .param("email", "admin.added@iiuc.ac.bd")
                        .param("initialPassword", "Initial123")
                        .param("confirmInitialPassword", "Initial123"))
                .andExpect(redirectedUrlPattern("/admin/users/*"));

        User created = userRepository.findByEmail("admin.added@iiuc.ac.bd").orElseThrow();
        assertThat(created.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(created.isEmailVerified()).isTrue();
        assertThat(passwordEncoder.matches("Initial123", created.getPasswordHash())).isTrue();
        assertThat(created.getStudentId()).isNotBlank();

        mockMvc.perform(formLogin("/login").userParameter("email")
                        .user("admin.added@iiuc.ac.bd").password("Initial123"))
                .andExpect(redirectedUrl("/student/dashboard"));
    }

    @Test
    void wrongPasswordOnPendingAccountRevealsNothing() throws Exception {
        registerStudent("quiet@iiuc.ac.bd");
        mockMvc.perform(formLogin("/login").userParameter("email").user("quiet@iiuc.ac.bd").password("Wrong123"))
                .andExpect(redirectedUrl("/login?error"));
        mockMvc.perform(formLogin("/login").userParameter("email").user("nobody@iiuc.ac.bd").password("Wrong123"))
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void studentIdsAreUniqueAndSequential() throws Exception {
        registerStudent("one@iiuc.ac.bd");
        registerStudent("two@iiuc.ac.bd");
        UserPrincipal admin = admin();
        Long first = userRepository.findByEmail("one@iiuc.ac.bd").orElseThrow().getId();
        Long second = userRepository.findByEmail("two@iiuc.ac.bd").orElseThrow().getId();

        mockMvc.perform(post("/admin/users/{id}/approve", second).with(user(admin)).with(csrf()));
        mockMvc.perform(post("/admin/users/{id}/approve", first).with(user(admin)).with(csrf()));

        assertThat(userRepository.findById(second).orElseThrow().getStudentId()).isEqualTo(expectedStudentId(1));
        assertThat(userRepository.findById(first).orElseThrow().getStudentId()).isEqualTo(expectedStudentId(2));
    }

    @Test
    void approvedInstructorAndStaffReachTheirDashboards() throws Exception {
        registerEmployee("/register/instructor", "teacher@iiuc.ac.bd", "EMP-401");
        registerEmployee("/register/staff", "officer@iiuc.ac.bd", "EMP-402");
        markEmailVerified("teacher@iiuc.ac.bd");
        markEmailVerified("officer@iiuc.ac.bd");
        UserPrincipal admin = admin();
        for (String email : new String[]{"teacher@iiuc.ac.bd", "officer@iiuc.ac.bd"}) {
            Long id = userRepository.findByEmail(email).orElseThrow().getId();
            mockMvc.perform(post("/admin/users/{id}/approve", id).with(user(admin)).with(csrf()));
        }
        mockMvc.perform(formLogin("/login").userParameter("email").user("teacher@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/instructor/dashboard"));
        mockMvc.perform(formLogin("/login").userParameter("email").user("officer@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/staff/dashboard"));
    }

    @Test
    void rejectedRegistrationCannotSignIn() throws Exception {
        registerEmployee("/register/staff", "fake@iiuc.ac.bd", "EMP-500");
        markEmailVerified("fake@iiuc.ac.bd");
        UserPrincipal admin = admin();
        Long id = userRepository.findByEmail("fake@iiuc.ac.bd").orElseThrow().getId();

        mockMvc.perform(post("/admin/users/{id}/reject", id).param("reason", "Employee ID not found")
                .with(user(admin)).with(csrf()));

        assertThat(userRepository.findById(id).orElseThrow().getStatus()).isEqualTo(AccountStatus.REJECTED);
        mockMvc.perform(formLogin("/login").userParameter("email").user("fake@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/login?rejected"));
    }

    @Test
    void nonAdminsCannotApproveAccounts() throws Exception {
        registerStudent("target@iiuc.ac.bd");
        Long id = userRepository.findByEmail("target@iiuc.ac.bd").orElseThrow().getId();
        UserPrincipal staff = UserPrincipal.from(saveUser("staff@iiuc.ac.bd", Role.STAFF, AccountStatus.ACTIVE));

        mockMvc.perform(post("/admin/users/{id}/approve", id).with(user(staff)).with(csrf()))
                .andExpect(status().isForbidden());
        assertThat(userRepository.findById(id).orElseThrow().getStatus()).isEqualTo(AccountStatus.PENDING_APPROVAL);
    }

    // ------------------------------------------------------------------ activation / deactivation

    @Test
    void deactivationBlocksLoginAndDeletesRememberMeTokens() throws Exception {
        saveUser("leaver@iiuc.ac.bd", Role.STUDENT, AccountStatus.ACTIVE);
        mockMvc.perform(post("/login").with(csrf())
                        .param("email", "leaver@iiuc.ac.bd").param("password", PASSWORD).param("remember-me", "on"))
                .andExpect(redirectedUrl("/student/dashboard"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM persistent_logins", Integer.class)).isEqualTo(1);

        UserPrincipal admin = admin();
        Long id = userRepository.findByEmail("leaver@iiuc.ac.bd").orElseThrow().getId();
        mockMvc.perform(post("/admin/users/{id}/deactivate", id).param("reason", "Left the university")
                .with(user(admin)).with(csrf()));

        assertThat(userRepository.findById(id).orElseThrow().getStatus()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM persistent_logins", Integer.class)).isZero();
        mockMvc.perform(formLogin("/login").userParameter("email").user("leaver@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/login?deactivated"));

        mockMvc.perform(post("/admin/users/{id}/activate", id).with(user(admin)).with(csrf()));
        mockMvc.perform(formLogin("/login").userParameter("email").user("leaver@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/student/dashboard"));
    }

    @Test
    void deactivationWithoutReasonIsRefused() throws Exception {
        User student = saveUser("stay@iiuc.ac.bd", Role.STUDENT, AccountStatus.ACTIVE);
        mockMvc.perform(post("/admin/users/{id}/deactivate", student.getId()).param("reason", "")
                .with(user(admin())).with(csrf()));
        assertThat(userRepository.findById(student.getId()).orElseThrow().getStatus()).isEqualTo(AccountStatus.ACTIVE);
    }

    // ------------------------------------------------------------------ login, remember-me, logout

    @Test
    void rememberMeIssuesPersistentCookie() throws Exception {
        saveUser("keep@iiuc.ac.bd", Role.INSTRUCTOR, AccountStatus.ACTIVE);
        MvcResult result = mockMvc.perform(post("/login").with(csrf())
                        .param("email", "keep@iiuc.ac.bd").param("password", PASSWORD).param("remember-me", "on"))
                .andExpect(cookie().exists(SecurityConfig.REMEMBER_ME_COOKIE))
                .andExpect(cookie().httpOnly(SecurityConfig.REMEMBER_ME_COOKIE, true))
                .andReturn();

        // The cookie alone (no session) signs the user back in.
        Cookie rememberMe = result.getResponse().getCookie(SecurityConfig.REMEMBER_ME_COOKIE);
        mockMvc.perform(get("/instructor/dashboard").cookie(rememberMe))
                .andExpect(status().isOk());
    }

    @Test
    void logoutEndsSessionAndClearsRememberMe() throws Exception {
        UserPrincipal student = UserPrincipal.from(saveUser("bye@iiuc.ac.bd", Role.STUDENT, AccountStatus.ACTIVE));
        mockMvc.perform(post("/logout").with(user(student)).with(csrf()))
                .andExpect(redirectedUrl("/login?logout"))
                .andExpect(cookie().maxAge(SecurityConfig.REMEMBER_ME_COOKIE, 0));
    }

    @Test
    void lastLoginTimeIsRecorded() throws Exception {
        saveUser("time@iiuc.ac.bd", Role.STAFF, AccountStatus.ACTIVE);
        mockMvc.perform(formLogin("/login").userParameter("email").user("time@iiuc.ac.bd").password(PASSWORD));
        assertThat(userRepository.findByEmail("time@iiuc.ac.bd").orElseThrow().getLastLoginAt()).isNotNull();
    }

    // ------------------------------------------------------------------ role-based access control

    @Test
    void anonymousVisitorsAreSentToLogin() throws Exception {
        for (String path : new String[]{"/admin/dashboard", "/student/dashboard", "/instructor/dashboard",
                "/staff/dashboard", "/admin/users", "/dashboard"}) {
            mockMvc.perform(get(path))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrlPattern("**/login"));
        }
    }

    @Test
    void eachRoleReachesOnlyItsOwnDashboard() throws Exception {
        String[] paths = {"/admin/dashboard", "/student/dashboard", "/instructor/dashboard", "/staff/dashboard"};
        for (Role role : Role.values()) {
            UserPrincipal principal = UserPrincipal.from(
                    saveUser(role.name().toLowerCase() + "@iiuc.ac.bd", role, AccountStatus.ACTIVE));
            for (String path : paths) {
                if (path.equals(role.getDashboardPath())) {
                    mockMvc.perform(get(path).with(user(principal))).andExpect(status().isOk());
                } else {
                    mockMvc.perform(get(path).with(user(principal))).andExpect(status().isForbidden());
                }
            }
            mockMvc.perform(get("/dashboard").with(user(principal)))
                    .andExpect(redirectedUrl(role.getDashboardPath()));
        }
    }

    @Test
    void studentDashboardShowsStudentId() throws Exception {
        User student = saveUser("idcheck@iiuc.ac.bd", Role.STUDENT, AccountStatus.ACTIVE);
        student.assignStudentId("S2699999");
        userRepository.saveAndFlush(student);
        mockMvc.perform(get("/student/dashboard").with(user(UserPrincipal.from(student))))
                .andExpect(content().string(containsString("S2699999")));
    }

    @Test
    void adminUserManagementPagesRender() throws Exception {
        UserPrincipal admin = admin();
        registerStudent("listed@iiuc.ac.bd");
        Long id = userRepository.findByEmail("listed@iiuc.ac.bd").orElseThrow().getId();

        mockMvc.perform(get("/admin/users").param("status", "PENDING_APPROVAL").param("q", "LISTED")
                        .with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("listed@iiuc.ac.bd")));
        mockMvc.perform(get("/admin/users/{id}", id).with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("REGISTER_STUDENT")));
        mockMvc.perform(get("/admin/dashboard").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"pending-count\">1<")));
    }

    // ------------------------------------------------------------------ first-admin setup

    @Test
    void setupCreatesFirstAdminOnceWithValidToken() throws Exception {
        mockMvc.perform(get("/setup")).andExpect(status().isOk());

        mockMvc.perform(post("/setup").with(csrf())
                        .param("setupToken", "wrong-token-wrong-token-wrong")
                        .param("fullName", "First Admin").param("email", "root@iiuc.ac.bd")
                        .param("password", PASSWORD).param("confirmPassword", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("setup token is not correct")));
        assertThat(userRepository.existsByRole(Role.ADMIN)).isFalse();

        mockMvc.perform(post("/setup").with(csrf())
                        .param("setupToken", SETUP_TOKEN)
                        .param("fullName", "First Admin").param("email", "root@iiuc.ac.bd")
                        .param("password", PASSWORD).param("confirmPassword", PASSWORD))
                .andExpect(redirectedUrl("/login?setup"));
        assertThat(userRepository.findByEmail("root@iiuc.ac.bd").orElseThrow().getRole()).isEqualTo(Role.ADMIN);

        // Setup is closed for good once an administrator exists.
        mockMvc.perform(get("/setup")).andExpect(status().isNotFound());
        mockMvc.perform(post("/setup").with(csrf())
                        .param("setupToken", SETUP_TOKEN)
                        .param("fullName", "Second Admin").param("email", "evil@iiuc.ac.bd")
                        .param("password", PASSWORD).param("confirmPassword", PASSWORD))
                .andExpect(status().isNotFound());
        assertThat(userRepository.existsByEmail("evil@iiuc.ac.bd")).isFalse();
    }

    @Test
    void homepageStillWorksForSignedInUsers() throws Exception {
        UserPrincipal student = UserPrincipal.from(saveUser("home@iiuc.ac.bd", Role.STUDENT, AccountStatus.ACTIVE));
        mockMvc.perform(get("/").with(user(student)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("My dashboard")));
    }
}
