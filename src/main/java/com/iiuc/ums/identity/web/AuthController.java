package com.iiuc.ums.identity.web;

import com.iiuc.ums.identity.dto.StaffRegistrationForm;
import com.iiuc.ums.identity.dto.StudentRegistrationForm;
import com.iiuc.ums.identity.dto.UserView;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.service.UserAccountService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.DuplicateEmailException;
import jakarta.validation.Valid;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Login page and self-registration for students, instructors and staff.
 * The login POST itself is handled by Spring Security. The role of a new account comes
 * only from the URL, never from a form field.
 */
@Controller
public class AuthController {

    static final String STUDENT_VIEW = "auth/register-student";
    static final String EMPLOYEE_VIEW = "auth/register-employee";

    private final UserAccountService accountService;

    public AuthController(UserAccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/login")
    public String login(Authentication authentication, Model model) {
        if (isSignedIn(authentication)) {
            return "redirect:/dashboard";
        }
        model.addAttribute("activeNav", "login");
        return "auth/login";
    }

    @GetMapping("/register")
    public String chooseRegistration(Authentication authentication, Model model) {
        if (isSignedIn(authentication)) {
            return "redirect:/dashboard";
        }
        model.addAttribute("activeNav", "register");
        return "auth/register-choice";
    }

    // ---------------------------------------------------------------- student

    @GetMapping("/register/student")
    public String studentForm(Authentication authentication, Model model) {
        if (isSignedIn(authentication)) {
            return "redirect:/dashboard";
        }
        model.addAttribute("form", new StudentRegistrationForm());
        model.addAttribute("activeNav", "register");
        return STUDENT_VIEW;
    }

    @PostMapping("/register/student")
    public String registerStudent(@Valid @ModelAttribute("form") StudentRegistrationForm form,
                                  BindingResult binding, Authentication authentication, Model model,
                                  RedirectAttributes redirect) {
        if (isSignedIn(authentication)) {
            return "redirect:/dashboard";
        }
        model.addAttribute("activeNav", "register");
        if (binding.hasErrors()) {
            form.clearPasswords();
            return STUDENT_VIEW;
        }
        try {
            UserView created = accountService.registerStudent(form);
            return submitted(created, redirect);
        } catch (DuplicateEmailException ex) {
            binding.rejectValue("email", "duplicate", ex.getMessage());
            form.clearPasswords();
            return STUDENT_VIEW;
        }
    }

    // ---------------------------------------------------------------- instructor / staff

    @GetMapping("/register/instructor")
    public String instructorForm(Authentication authentication, Model model) {
        return employeeForm(authentication, model, Role.INSTRUCTOR);
    }

    @PostMapping("/register/instructor")
    public String registerInstructor(@Valid @ModelAttribute("form") StaffRegistrationForm form,
                                     BindingResult binding, Authentication authentication, Model model,
                                     RedirectAttributes redirect) {
        return registerEmployee(form, binding, authentication, model, redirect, Role.INSTRUCTOR);
    }

    @GetMapping("/register/staff")
    public String staffForm(Authentication authentication, Model model) {
        return employeeForm(authentication, model, Role.STAFF);
    }

    @PostMapping("/register/staff")
    public String registerStaff(@Valid @ModelAttribute("form") StaffRegistrationForm form,
                                BindingResult binding, Authentication authentication, Model model,
                                RedirectAttributes redirect) {
        return registerEmployee(form, binding, authentication, model, redirect, Role.STAFF);
    }

    @GetMapping("/register/submitted")
    public String submittedPage(Model model) {
        if (!model.containsAttribute("submittedRole")) {
            return "redirect:/register";
        }
        model.addAttribute("activeNav", "register");
        return "auth/register-submitted";
    }

    // ---------------------------------------------------------------- helpers

    private String employeeForm(Authentication authentication, Model model, Role role) {
        if (isSignedIn(authentication)) {
            return "redirect:/dashboard";
        }
        model.addAttribute("form", new StaffRegistrationForm());
        addEmployeeAttributes(model, role);
        return EMPLOYEE_VIEW;
    }

    private String registerEmployee(StaffRegistrationForm form, BindingResult binding,
                                    Authentication authentication, Model model,
                                    RedirectAttributes redirect, Role role) {
        if (isSignedIn(authentication)) {
            return "redirect:/dashboard";
        }
        addEmployeeAttributes(model, role);
        if (binding.hasErrors()) {
            form.clearPasswords();
            return EMPLOYEE_VIEW;
        }
        try {
            UserView created = accountService.registerEmployee(form, role);
            return submitted(created, redirect);
        } catch (DuplicateEmailException ex) {
            binding.rejectValue("email", "duplicate", ex.getMessage());
        } catch (BusinessException ex) {
            binding.rejectValue("employeeId", "duplicate", ex.getMessage());
        }
        form.clearPasswords();
        return EMPLOYEE_VIEW;
    }

    private static void addEmployeeAttributes(Model model, Role role) {
        model.addAttribute("activeNav", "register");
        model.addAttribute("roleLabel", role.getDisplayName());
        model.addAttribute("formAction", role == Role.INSTRUCTOR ? "/register/instructor" : "/register/staff");
    }

    private static String submitted(UserView created, RedirectAttributes redirect) {
        redirect.addFlashAttribute("submittedRole", created.role().getDisplayName());
        redirect.addFlashAttribute("submittedActive", created.status() == AccountStatus.ACTIVE);
        redirect.addFlashAttribute("submittedStudentId", created.studentId());
        return "redirect:/register/submitted";
    }

    static boolean isSignedIn(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }
}
