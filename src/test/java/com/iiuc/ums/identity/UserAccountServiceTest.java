package com.iiuc.ums.identity;

import com.iiuc.ums.identity.dto.StaffRegistrationForm;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.academics.repository.DepartmentRepository;
import com.iiuc.ums.academics.repository.ProgramRepository;
import com.iiuc.ums.identity.service.EmailVerificationService;
import com.iiuc.ums.identity.service.StudentIdGenerator;
import com.iiuc.ums.people.service.StudentProfileService;
import com.iiuc.ums.shared.security.TokenHasher;
import org.springframework.context.ApplicationEventPublisher;
import java.time.LocalDateTime;
import com.iiuc.ums.identity.service.UserAccountService;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.config.AppProperties;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.security.SessionInvalidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Business rules of the account lifecycle, without Spring or a database.
 */
@ExtendWith(MockitoExtension.class)
class UserAccountServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private StudentIdGenerator studentIdGenerator;
    @Mock
    private SessionInvalidator sessionInvalidator;
    @Mock
    private AuditService auditService;
    @Mock
    private EmailVerificationService emailVerification;
    @Mock
    private StudentProfileService profiles;
    @Mock
    private DepartmentRepository departments;
    @Mock
    private ProgramRepository programs;
    @Mock
    private TokenHasher tokenHasher;
    @Mock
    private ApplicationEventPublisher events;

    private UserAccountService service;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties(null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        service = new UserAccountService(userRepository, passwordEncoder, studentIdGenerator, sessionInvalidator,
                auditService, props, Clock.systemDefaultZone(), emailVerification, profiles, departments, programs,
                tokenHasher, events);
    }

    private static User user(Role role, AccountStatus status) {
        return new User("Test Person", "t@iiuc.ac.bd", "HASH", null, role, status);
    }

    @Test
    void employeeRegistrationRefusesNonEmployeeRoles() {
        StaffRegistrationForm form = new StaffRegistrationForm();
        assertThatThrownBy(() -> service.registerEmployee(form, Role.ADMIN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.registerEmployee(form, Role.STUDENT))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(userRepository);
    }

    @Test
    void approvingPendingStudentAssignsStudentId() {
        User student = user(Role.STUDENT, AccountStatus.PENDING_APPROVAL);
        when(userRepository.findById(5L)).thenReturn(Optional.of(student));
        when(studentIdGenerator.nextId()).thenReturn("S2600007");

        service.approve(5L, 1L);

        assertThat(student.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(student.getStudentId()).isEqualTo("S2600007");
        assertThat(student.getStatusChangedBy()).isEqualTo(1L);
    }

    @Test
    void approvingInstructorDoesNotCreateStudentId() {
        User instructor = user(Role.INSTRUCTOR, AccountStatus.PENDING_APPROVAL);
        when(userRepository.findById(6L)).thenReturn(Optional.of(instructor));

        service.approve(6L, 1L);

        assertThat(instructor.getStatus()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(instructor.getStudentId()).isNull();
        verify(studentIdGenerator, never()).nextId();
    }

    @Test
    void activeAccountsCannotBeApprovedAgain() {
        when(userRepository.findById(7L)).thenReturn(Optional.of(user(Role.STUDENT, AccountStatus.ACTIVE)));
        assertThatThrownBy(() -> service.approve(7L, 1L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void rejectionNeedsAReason() {
        when(userRepository.findById(8L)).thenReturn(Optional.of(user(Role.STAFF, AccountStatus.PENDING_APPROVAL)));
        assertThatThrownBy(() -> service.reject(8L, 1L, " ")).isInstanceOf(BusinessException.class);
    }

    @Test
    void adminCannotDeactivateThemselves() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(Role.ADMIN, AccountStatus.ACTIVE)));
        assertThatThrownBy(() -> service.deactivate(1L, 1L, "testing"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("own account");
    }

    @Test
    void lastActiveAdminCannotBeDeactivated() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(Role.ADMIN, AccountStatus.ACTIVE)));
        when(userRepository.countByRoleAndStatus(Role.ADMIN, AccountStatus.ACTIVE)).thenReturn(1L);
        assertThatThrownBy(() -> service.deactivate(2L, 1L, "testing"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("last active administrator");
    }

    @Test
    void deactivationSignsTheUserOutEverywhere() {
        User student = user(Role.STUDENT, AccountStatus.ACTIVE);
        when(userRepository.findById(9L)).thenReturn(Optional.of(student));

        service.deactivate(9L, 1L, "Left the university");

        assertThat(student.getStatus()).isEqualTo(AccountStatus.DEACTIVATED);
        assertThat(student.getStatusReason()).isEqualTo("Left the university");
        verify(sessionInvalidator).signOutEverywhere(any(), anyString());
    }

    @Test
    void studentIdCanNeverChange() {
        User student = user(Role.STUDENT, AccountStatus.ACTIVE);
        student.assignStudentId("S2600001");
        assertThatThrownBy(() -> student.assignStudentId("S2600002")).isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------------ Phase 3: lockout and roles

    @Test
    void fiveWrongPasswordsLockTheAccountForFifteenMinutes() {
        User user = user(Role.STUDENT, AccountStatus.ACTIVE);
        LocalDateTime now = LocalDateTime.of(2026, 12, 1, 10, 0);
        for (int i = 1; i < User.MAX_FAILED_LOGINS; i++) {
            assertThat(user.registerFailedLogin(now)).isFalse();
        }
        assertThat(user.registerFailedLogin(now)).isTrue();
        assertThat(user.isLocked(now.plusMinutes(14))).isTrue();
        assertThat(user.isLocked(now.plusMinutes(User.LOCK_MINUTES).plusSeconds(1))).isFalse();
        user.clearLoginFailures();
        assertThat(user.isLocked(now)).isFalse();
    }

    @Test
    void failedLoginForUnknownEmailDoesNothing() {
        when(userRepository.findByEmail("ghost@iiuc.ac.bd")).thenReturn(Optional.empty());
        service.recordFailedLogin("Ghost@IIUC.ac.bd");
        verifyNoInteractions(auditService);
    }

    @Test
    void studentsCannotBeTurnedIntoStaffAndAdminsCannotChangeTheirOwnRole() {
        when(userRepository.findById(3L)).thenReturn(Optional.of(user(Role.STUDENT, AccountStatus.ACTIVE)));
        assertThatThrownBy(() -> service.changeRole(3L, Role.ADMIN, 1L)).isInstanceOf(BusinessException.class);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user(Role.ADMIN, AccountStatus.ACTIVE)));
        assertThatThrownBy(() -> service.changeRole(1L, Role.STAFF, 1L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void roleChangeSignsTheUserOut() {
        User staff = user(Role.STAFF, AccountStatus.ACTIVE);
        when(userRepository.findById(4L)).thenReturn(Optional.of(staff));
        service.changeRole(4L, Role.INSTRUCTOR, 1L);
        assertThat(staff.getRole()).isEqualTo(Role.INSTRUCTOR);
        verify(sessionInvalidator).signOutEverywhere(any(), anyString());
    }
}
