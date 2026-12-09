package com.iiuc.ums.identity;

import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.shared.mail.EmailMessage;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.support.TestDatabase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Phase 3 end to end: email verification, OTP password reset, generic answers and login lockout.
 * Emails are captured as application events instead of being sent.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@RecordApplicationEvents
class RecoveryFlowIntegrationTest {

    static final String PASSWORD = "Secret123";

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository users;
    @Autowired private PasswordEncoder encoder;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ApplicationEvents events;

    @BeforeEach
    void clean() {
        TestDatabase.clean(jdbc);
    }

    private User saveUser(String email, boolean verified) {
        User u = new User("Test Person", email, encoder.encode(PASSWORD), null, Role.STUDENT, AccountStatus.ACTIVE);
        u.setEmailVerified(verified);
        return users.saveAndFlush(u);
    }

    private List<EmailMessage> mails(String template) {
        return events.stream(EmailMessage.class).filter(m -> m.template().equals(template)).toList();
    }

    @Test
    void registrationSendsAVerificationLinkThatWorksOnce() throws Exception {
        mockMvc.perform(post("/register/student").with(csrf())
                        .param("fullName", "New Student").param("email", "fresh@iiuc.ac.bd")
                        .param("password", PASSWORD).param("confirmPassword", PASSWORD))
                .andExpect(redirectedUrl("/register/submitted"));

        List<EmailMessage> sent = mails("verify-email");
        assertThat(sent).hasSize(1);
        String link = (String) sent.get(0).variables().get("link");
        String token = link.substring(link.indexOf("token=") + 6);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM verification_tokens WHERE token_hash = ?", Integer.class, token))
                .as("the raw token is never stored").isZero();

        mockMvc.perform(get("/verify-email").param("token", token))
                .andExpect(view().name("auth/email-verified")).andExpect(model().attribute("verified", true));
        assertThat(users.findByEmail("fresh@iiuc.ac.bd").orElseThrow().isEmailVerified()).isTrue();

        mockMvc.perform(get("/verify-email").param("token", token))
                .andExpect(model().attribute("verified", false));
    }

    @Test
    void unverifiedAccountsCannotSignIn() throws Exception {
        saveUser("unverified@iiuc.ac.bd", false);
        mockMvc.perform(formLogin("/login").userParameter("email").user("unverified@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/login?unverified"));
    }

    @Test
    void otpResetChangesThePasswordAndTheCodeNeverReachesThePage() throws Exception {
        saveUser("sadia@iiuc.ac.bd", true);
        MockHttpSession session = new MockHttpSession();

        String page = mockMvc.perform(post("/forgot-password").session(session).with(csrf()).param("email", "sadia@iiuc.ac.bd"))
                .andExpect(redirectedUrl("/forgot-password/verify")).andReturn().getResponse().getContentAsString();
        String code = (String) mails("password-otp").get(0).variables().get("code");
        assertThat(code).matches("\\d{6}");

        String verifyPage = mockMvc.perform(get("/forgot-password/verify").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page + verifyPage).doesNotContain(code);

        // reset page is refused before the code is verified
        mockMvc.perform(get("/forgot-password/reset").session(new MockHttpSession())).andExpect(redirectedUrl("/forgot-password"));

        mockMvc.perform(post("/forgot-password/verify").session(session).with(csrf())
                        .param("email", "sadia@iiuc.ac.bd").param("code", code))
                .andExpect(redirectedUrl("/forgot-password/reset"));
        mockMvc.perform(post("/forgot-password/reset").session(session).with(csrf())
                        .param("password", "NewSecret456").param("confirmPassword", "NewSecret456"))
                .andExpect(redirectedUrl("/login?reset"));

        mockMvc.perform(formLogin("/login").userParameter("email").user("sadia@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/login?error"));
        mockMvc.perform(formLogin("/login").userParameter("email").user("sadia@iiuc.ac.bd").password("NewSecret456"))
                .andExpect(redirectedUrl("/student/dashboard"));

        // the same code cannot be used again
        MockHttpSession again = new MockHttpSession();
        mockMvc.perform(post("/forgot-password/verify").session(again).with(csrf())
                        .param("email", "sadia@iiuc.ac.bd").param("code", code))
                .andExpect(view().name("auth/verify-otp"));
    }

    @Test
    void unknownEmailGetsTheSameAnswerAndNoEmail() throws Exception {
        mockMvc.perform(post("/forgot-password").with(csrf()).param("email", "nobody@iiuc.ac.bd"))
                .andExpect(redirectedUrl("/forgot-password/verify"));
        assertThat(mails("password-otp")).isEmpty();
    }

    @Test
    void fiveWrongPasswordsLockTheAccount() throws Exception {
        User u = saveUser("locked@iiuc.ac.bd", true);
        for (int i = 0; i < User.MAX_FAILED_LOGINS; i++) {
            mockMvc.perform(formLogin("/login").userParameter("email").user("locked@iiuc.ac.bd").password("Wrong123"))
                    .andExpect(redirectedUrl("/login?error"));
        }
        mockMvc.perform(formLogin("/login").userParameter("email").user("locked@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/login?locked"));

        User admin = users.saveAndFlush(adminUser());
        mockMvc.perform(post("/admin/users/{id}/unlock", u.getId()).with(user(UserPrincipal.from(admin))).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(formLogin("/login").userParameter("email").user("locked@iiuc.ac.bd").password(PASSWORD))
                .andExpect(redirectedUrl("/student/dashboard"));
    }

    private User adminUser() {
        User a = new User("Admin", "admin@iiuc.ac.bd", encoder.encode(PASSWORD), null, Role.ADMIN, AccountStatus.ACTIVE);
        a.setEmailVerified(true);
        return a;
    }
}
