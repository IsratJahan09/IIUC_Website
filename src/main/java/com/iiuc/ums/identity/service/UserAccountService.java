package com.iiuc.ums.identity.service;

import com.iiuc.ums.academics.repository.DepartmentRepository;
import com.iiuc.ums.academics.repository.ProgramRepository;
import com.iiuc.ums.identity.dto.AccountStats;
import com.iiuc.ums.identity.dto.StaffRegistrationForm;
import com.iiuc.ums.identity.dto.StudentRegistrationForm;
import com.iiuc.ums.identity.dto.UserCreateForm;
import com.iiuc.ums.identity.dto.UserEditForm;
import com.iiuc.ums.identity.dto.UserView;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.people.entity.StudentProfile;
import com.iiuc.ums.people.service.StudentProfileService;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.config.AppProperties;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.DuplicateEmailException;
import com.iiuc.ums.shared.exception.InvalidPasswordException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.mail.EmailMessage;
import com.iiuc.ums.shared.security.SessionInvalidator;
import com.iiuc.ums.shared.security.TokenHasher;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;

/**
 * Account lifecycle: registration (with email verification), approval, rejection, activation,
 * deactivation, admin-created accounts, role changes, login lockout and password change.
 * <pre>
 *   register ──► PENDING_APPROVAL ──approve──► ACTIVE and verified (students get their ID)
 *   PENDING ──reject──► REJECTED ──approve──► ACTIVE
 *   ACTIVE ──deactivate──► DEACTIVATED ──activate──► ACTIVE
 * </pre>
 */
@Service
@Transactional(readOnly = true)
public class UserAccountService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final StudentIdGenerator studentIdGenerator;
    private final SessionInvalidator sessionInvalidator;
    private final AuditService auditService;
    private final AppProperties properties;
    private final Clock clock;
    private final EmailVerificationService emailVerification;
    private final StudentProfileService profiles;
    private final DepartmentRepository departments;
    private final ProgramRepository programs;
    private final TokenHasher tokenHasher;
    private final ApplicationEventPublisher events;

    public UserAccountService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                              StudentIdGenerator studentIdGenerator, SessionInvalidator sessionInvalidator,
                              AuditService auditService, AppProperties properties, Clock clock,
                              EmailVerificationService emailVerification, StudentProfileService profiles,
                              DepartmentRepository departments, ProgramRepository programs, TokenHasher tokenHasher,
                              ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.studentIdGenerator = studentIdGenerator;
        this.sessionInvalidator = sessionInvalidator;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
        this.emailVerification = emailVerification;
        this.profiles = profiles;
        this.departments = departments;
        this.programs = programs;
        this.tokenHasher = tokenHasher;
        this.events = events;
    }

    // ------------------------------------------------------------------ registration

    /** Student self-registration. A verification email is sent; approval follows (unless auto-approve). */
    @Transactional
    public UserView registerStudent(StudentRegistrationForm form) {
        String email = requireUniqueEmail(form.getEmail());
        boolean autoApprove = properties.registration().studentAutoApprove();
        User user = new User(clean(form.getFullName()), email, passwordEncoder.encode(form.getPassword()),
                blankToNull(form.getPhone()), Role.STUDENT,
                autoApprove ? AccountStatus.ACTIVE : AccountStatus.PENDING_APPROVAL);
        if (autoApprove) {
            user.assignStudentId(studentIdGenerator.nextId());
        }
        User saved = save(user);
        profiles.profileOf(saved.getId());
        auditService.recordAnonymous(email, "REGISTER_STUDENT", AuditService.TARGET_USER, saved.getId(),
                autoApprove ? "auto-approved, student ID " + saved.getStudentId() : "awaiting approval");
        emailVerification.sendVerification(saved);
        return UserView.from(saved);
    }

    /** Instructor or staff self-registration. Always waits for administrator approval. */
    @Transactional
    public UserView registerEmployee(StaffRegistrationForm form, Role role) {
        if (role != Role.INSTRUCTOR && role != Role.STAFF) {
            throw new IllegalArgumentException("Only INSTRUCTOR or STAFF may register as employees");
        }
        String email = requireUniqueEmail(form.getEmail());
        String employeeId = clean(form.getEmployeeId()).toUpperCase(Locale.ROOT);
        if (userRepository.existsByEmployeeIdIgnoreCase(employeeId)) {
            throw new BusinessException("This employee ID is already registered.");
        }
        User user = new User(clean(form.getFullName()), email, passwordEncoder.encode(form.getPassword()),
                blankToNull(form.getPhone()), role, AccountStatus.PENDING_APPROVAL);
        user.setEmployeeId(employeeId);
        user.setDesignation(clean(form.getDesignation()));
        User saved = save(user);
        auditService.recordAnonymous(email, "REGISTER_" + role.name(), AuditService.TARGET_USER, saved.getId(),
                "awaiting approval");
        emailVerification.sendVerification(saved);
        return UserView.from(saved);
    }

    // ------------------------------------------------------------------ admin: create / edit / role

    /**
     * Admin creates an active account directly. The person receives a welcome email and sets their own
     * password with "Forgot password" (the admin never knows it).
     */
    @Transactional
    public UserView createByAdmin(UserCreateForm f) {
        String email = requireUniqueEmail(f.getEmail());
        Role role = f.getRole();
        String employeeId = f.getEmployeeId() == null || f.getEmployeeId().isBlank() ? null
                : f.getEmployeeId().trim().toUpperCase(Locale.ROOT);
        if (role != Role.STUDENT && employeeId != null && userRepository.existsByEmployeeIdIgnoreCase(employeeId)) {
            throw new BusinessException("This employee ID is already registered.");
        }
        String initialPassword = f.getInitialPassword() == null || f.getInitialPassword().isBlank()
                ? tokenHasher.randomToken() : f.getInitialPassword();
        User user = new User(clean(f.getFullName()), email, passwordEncoder.encode(initialPassword),
                blankToNull(f.getPhone()), role, AccountStatus.ACTIVE);
        user.setEmailVerified(true);
        if (role == Role.STUDENT) {
            user.assignStudentId(studentIdGenerator.nextId());
        } else {
            user.setEmployeeId(employeeId);
            user.setDesignation(blankToNull(f.getDesignation()));
            if (f.getDepartmentId() != null) {
                user.setDepartment(departments.findById(f.getDepartmentId()).orElse(null));
            }
        }
        User saved = save(user);
        if (role == Role.STUDENT) {
            StudentProfile p = profiles.profileOf(saved.getId());
            p.setProgram(f.getProgramId() == null ? null
                    : programs.findById(f.getProgramId()).orElseThrow(() -> new BusinessException("Program not found.")));
            p.setAdmissionDate(f.getAdmissionDate());
        }
        auditService.record("CREATE_USER", AuditService.TARGET_USER, saved.getId(),
                role.name() + (saved.getStudentId() != null ? ", student ID " + saved.getStudentId() : ""));
        events.publishEvent(new EmailMessage(email, "Your IIUC UMS account", "welcome",
                Map.of("name", saved.getFullName(), "role", role.getDisplayName(),
                        "studentId", saved.getStudentId() == null ? "" : saved.getStudentId())));
        return UserView.from(saved);
    }

    public UserEditForm editFormFor(Long userId) {
        User u = getEntity(userId);
        UserEditForm f = new UserEditForm();
        f.setFullName(u.getFullName());
        f.setPhone(u.getPhone());
        f.setDesignation(u.getDesignation());
        f.setDepartmentId(u.getDepartment() == null ? null : u.getDepartment().getId());
        if (u.getRole() == Role.STUDENT) {
            StudentProfile p = profiles.profileOf(userId);
            f.setProgramId(p.getProgram() == null ? null : p.getProgram().getId());
            f.setAdmissionDate(p.getAdmissionDate());
        }
        return f;
    }

    @Transactional
    public void updateByAdmin(Long userId, UserEditForm f) {
        User u = getEntity(userId);
        u.setFullName(clean(f.getFullName()));
        u.setPhone(blankToNull(f.getPhone()));
        if (u.getRole() == Role.STUDENT) {
            StudentProfile p = profiles.profileOf(userId);
            p.setProgram(f.getProgramId() == null ? null
                    : programs.findById(f.getProgramId()).orElseThrow(() -> new BusinessException("Program not found.")));
            p.setAdmissionDate(f.getAdmissionDate());
        } else {
            u.setDesignation(blankToNull(f.getDesignation()));
            u.setDepartment(f.getDepartmentId() == null ? null : departments.findById(f.getDepartmentId()).orElse(null));
        }
        auditService.record("UPDATE_USER", AuditService.TARGET_USER, userId, null);
    }

    /** Role changes between ADMIN, INSTRUCTOR and STAFF. Students keep their role (their records depend on it). */
    @Transactional
    public void changeRole(Long userId, Role newRole, Long adminId) {
        User u = getEntity(userId);
        if (userId.equals(adminId)) {
            throw new BusinessException("You cannot change your own role.");
        }
        if (u.getRole() == Role.STUDENT || newRole == Role.STUDENT) {
            throw new BusinessException("Student accounts cannot be converted to or from other roles.");
        }
        if (u.getRole() == newRole) {
            return;
        }
        if (u.getRole() == Role.ADMIN && userRepository.countByRoleAndStatus(Role.ADMIN, AccountStatus.ACTIVE) <= 1) {
            throw new BusinessException("The last active administrator cannot lose the ADMIN role.");
        }
        Role old = u.getRole();
        u.setRole(newRole);
        sessionInvalidator.signOutEverywhere(u.getId(), u.getEmail()); // new permissions apply at next sign-in
        auditService.record("CHANGE_ROLE", AuditService.TARGET_USER, userId, old + " -> " + newRole);
    }

    // ------------------------------------------------------------------ admin: lifecycle

    @Transactional
    public UserView approve(Long userId, Long adminId) {
        User user = getEntity(userId);
        if (user.getStatus() != AccountStatus.PENDING_APPROVAL && user.getStatus() != AccountStatus.REJECTED) {
            throw new BusinessException("Only pending or rejected accounts can be approved.");
        }
        // Approval is the administrator's explicit confirmation; don't leave an approved account
        // blocked on an email link when the deployment has no SMTP service configured.
        user.setEmailVerified(true);
        user.changeStatus(AccountStatus.ACTIVE, adminId, null);
        if (user.getRole() == Role.STUDENT && user.getStudentId() == null) {
            user.assignStudentId(studentIdGenerator.nextId());
        }
        auditService.record("APPROVE_USER", AuditService.TARGET_USER, userId,
                user.getRole().name() + (user.getStudentId() != null ? ", student ID " + user.getStudentId() : ""));
        events.publishEvent(new EmailMessage(user.getEmail(), "Your account has been approved", "notification",
                Map.of("name", user.getFullName(),
                        "headline", "Your " + user.getRole().getDisplayName() + " account is now active.",
                        "detail", user.getStudentId() != null ? "Your student ID is " + user.getStudentId() + "." : "You can sign in now.",
                        "link", "/login")));
        return UserView.from(user);
    }

    @Transactional
    public UserView reject(Long userId, Long adminId, String reason) {
        User user = getEntity(userId);
        if (user.getStatus() != AccountStatus.PENDING_APPROVAL) {
            throw new BusinessException("Only pending registrations can be rejected.");
        }
        String why = requireReason(reason);
        user.changeStatus(AccountStatus.REJECTED, adminId, why);
        auditService.record("REJECT_USER", AuditService.TARGET_USER, userId, why);
        return UserView.from(user);
    }

    /** Blocks sign-in immediately: open sessions end and remember-me tokens are deleted. */
    @Transactional
    public UserView deactivate(Long userId, Long adminId, String reason) {
        User user = getEntity(userId);
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException("Only active accounts can be deactivated.");
        }
        if (userId.equals(adminId)) {
            throw new BusinessException("You cannot deactivate your own account.");
        }
        if (user.getRole() == Role.ADMIN
                && userRepository.countByRoleAndStatus(Role.ADMIN, AccountStatus.ACTIVE) <= 1) {
            throw new BusinessException("The last active administrator cannot be deactivated.");
        }
        String why = requireReason(reason);
        user.changeStatus(AccountStatus.DEACTIVATED, adminId, why);
        sessionInvalidator.signOutEverywhere(user.getId(), user.getEmail());
        auditService.record("DEACTIVATE_USER", AuditService.TARGET_USER, userId, why);
        return UserView.from(user);
    }

    @Transactional
    public UserView activate(Long userId, Long adminId) {
        User user = getEntity(userId);
        if (user.getStatus() != AccountStatus.DEACTIVATED) {
            throw new BusinessException("Only deactivated accounts can be re-activated.");
        }
        user.changeStatus(AccountStatus.ACTIVE, adminId, null);
        if (user.getRole() == Role.STUDENT && user.getStudentId() == null) {
            user.assignStudentId(studentIdGenerator.nextId());
        }
        auditService.record("ACTIVATE_USER", AuditService.TARGET_USER, userId, null);
        return UserView.from(user);
    }

    /** Admin lifts a temporary login lock early. */
    @Transactional
    public void unlock(Long userId) {
        getEntity(userId).clearLoginFailures();
        auditService.record("UNLOCK_USER", AuditService.TARGET_USER, userId, null);
    }

    // ------------------------------------------------------------------ first administrator

    @Transactional
    public UserView createFirstAdmin(String fullName, String rawEmail, String rawPassword) {
        if (userRepository.existsByRole(Role.ADMIN)) {
            throw new BusinessException("An administrator already exists.");
        }
        String email = requireUniqueEmail(rawEmail);
        User admin = new User(clean(fullName), email, passwordEncoder.encode(rawPassword), null,
                Role.ADMIN, AccountStatus.ACTIVE);
        admin.setEmailVerified(true);
        User saved = save(admin);
        auditService.recordAnonymous(email, "SETUP_FIRST_ADMIN", AuditService.TARGET_USER, saved.getId(), null);
        return UserView.from(saved);
    }

    public boolean adminExists() {
        return userRepository.existsByRole(Role.ADMIN);
    }

    // ------------------------------------------------------------------ login bookkeeping, password

    @Transactional
    public void recordLogin(Long userId) {
        userRepository.findById(userId).ifPresent(u -> {
            u.setLastLoginAt(LocalDateTime.now(clock));
            u.clearLoginFailures();
        });
    }

    /** Counts a wrong password for an existing account (unknown emails are ignored silently). */
    @Transactional
    public void recordFailedLogin(String rawEmail) {
        if (rawEmail == null) {
            return;
        }
        userRepository.findByEmail(EmailNormalizer.normalize(rawEmail)).ifPresent(u -> {
            if (u.registerFailedLogin(LocalDateTime.now(clock))) {
                auditService.recordAnonymous(u.getEmail(), "ACCOUNT_LOCKED", AuditService.TARGET_USER, u.getId(),
                        User.MAX_FAILED_LOGINS + " wrong passwords");
            }
        });
    }

    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = getEntity(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new InvalidPasswordException("Current password is incorrect.");
        }
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new InvalidPasswordException("New password must be different from the current password.");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        auditService.record("CHANGE_PASSWORD", AuditService.TARGET_USER, userId, null);
        events.publishEvent(new EmailMessage(user.getEmail(), "Your password was changed", "password-changed",
                Map.of("name", user.getFullName())));
    }

    // ------------------------------------------------------------------ queries

    public UserView getUser(Long userId) {
        return UserView.from(getEntity(userId));
    }

    public User entity(Long userId) {
        return getEntity(userId);
    }

    public Page<UserView> search(Role role, AccountStatus status, String query, Pageable pageable) {
        String q = query == null || query.isBlank() ? null : "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
        return userRepository.search(role, status, q, pageable).map(UserView::from);
    }

    public AccountStats stats() {
        return new AccountStats(
                userRepository.countByRoleAndStatus(Role.STUDENT, AccountStatus.ACTIVE),
                userRepository.countByRoleAndStatus(Role.INSTRUCTOR, AccountStatus.ACTIVE),
                userRepository.countByRoleAndStatus(Role.STAFF, AccountStatus.ACTIVE),
                userRepository.countByRoleAndStatus(Role.ADMIN, AccountStatus.ACTIVE),
                userRepository.countByStatus(AccountStatus.PENDING_APPROVAL),
                userRepository.countByStatus(AccountStatus.DEACTIVATED));
    }

    // ------------------------------------------------------------------ helpers

    private String requireUniqueEmail(String rawEmail) {
        String email = EmailNormalizer.normalize(rawEmail);
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateEmailException();
        }
        return email;
    }

    private User save(User user) {
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateEmailException();
        }
    }

    private User getEntity(Long userId) {
        return userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private static String requireReason(String reason) {
        String why = reason == null ? "" : reason.trim();
        if (why.length() < 3 || why.length() > 255) {
            throw new BusinessException("Please give a reason (3-255 characters).");
        }
        return why;
    }

    private static String clean(String value) {
        return value == null ? null : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
