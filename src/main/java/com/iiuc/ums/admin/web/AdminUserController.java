package com.iiuc.ums.admin.web;

import com.iiuc.ums.academics.service.AcademicService;
import com.iiuc.ums.identity.dto.UserCreateForm;
import com.iiuc.ums.identity.dto.UserEditForm;
import com.iiuc.ums.identity.dto.UserView;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.service.UserAccountService;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.security.UserPrincipal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import com.iiuc.ums.shared.exception.DuplicateEmailException;
import com.iiuc.ums.shared.mail.MailService;
import com.iiuc.ums.people.service.StudentProfileService;
import jakarta.validation.Valid;

import java.util.Map;

/**
 * Administrator account management: search, approve / reject registrations,
 * activate / deactivate accounts. Only ADMIN can reach /admin/** (SecurityConfig).
 */
@Controller
@RequestMapping("/admin/users")
public class AdminUserController {

    static final int PAGE_SIZE = 15;

    /** Whitelist of sortable columns (request value -> entity property). */
    private static final Map<String, String> SORTABLE = Map.of(
            "name", "fullName",
            "email", "email",
            "role", "role",
            "status", "status",
            "created", "createdAt");

    private final UserAccountService accountService;
    private final AuditService auditService;
    private final AcademicService academics;
    private final StudentProfileService profiles;
    private final MailService mailService;

    public AdminUserController(UserAccountService accountService, AuditService auditService, AcademicService academics,
                               StudentProfileService profiles, MailService mailService) {
        this.accountService = accountService;
        this.auditService = auditService;
        this.academics = academics;
        this.profiles = profiles;
        this.mailService = mailService;
    }

    // ------------------------------------------------------------------ create / edit / role

    @GetMapping("/new")
    public String createForm(@RequestParam(required = false) Role role, Model model) {
        UserCreateForm form = new UserCreateForm();
        form.setRole(role == null ? Role.STUDENT : role);
        model.addAttribute("form", form);
        return createView(model);
    }

    @PostMapping("/new")
    public String create(@Valid @ModelAttribute("form") UserCreateForm form, BindingResult binding, Model model,
                         RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                UserView created = accountService.createByAdmin(form);
                redirect.addFlashAttribute("successMessage", created.fullName() + " created"
                        + (created.studentId() != null ? " with student ID " + created.studentId() : "")
                        + (mailService.isEnabled()
                        ? ". A welcome email explains how to set a password."
                        : ". Share the initial password with the user through a private channel."));
                return "redirect:/admin/users/" + created.id();
            } catch (DuplicateEmailException ex) {
                binding.rejectValue("email", "duplicate", ex.getMessage());
            } catch (BusinessException ex) {
                binding.reject("create", ex.getMessage());
            }
        }
        if (!mailService.isEnabled() && (form.getInitialPassword() == null || form.getInitialPassword().isBlank())) {
            binding.rejectValue("initialPassword", "required", "Set an initial password because email is not configured.");
        }
        form.clearPasswords();
        return createView(model);
    }

    private String createView(Model model) {
        model.addAttribute("roles", Role.values());
        model.addAttribute("departments", academics.departments());
        model.addAttribute("programs", academics.programs());
        model.addAttribute("mailEnabled", mailService.isEnabled());
        model.addAttribute("activeNav", "users");
        return "admin/user-form";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model) {
        model.addAttribute("form", accountService.editFormFor(id));
        return editView(id, model);
    }

    @PostMapping("/{id}/edit")
    public String edit(@PathVariable Long id, @Valid @ModelAttribute("form") UserEditForm form, BindingResult binding,
                       Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                accountService.updateByAdmin(id, form);
                redirect.addFlashAttribute("successMessage", "Account updated.");
                return "redirect:/admin/users/" + id;
            } catch (BusinessException ex) {
                binding.reject("edit", ex.getMessage());
            }
        }
        return editView(id, model);
    }

    private String editView(Long id, Model model) {
        model.addAttribute("user", accountService.getUser(id));
        model.addAttribute("departments", academics.departments());
        model.addAttribute("programs", academics.programs());
        model.addAttribute("activeNav", "users");
        return "admin/user-edit";
    }

    @PostMapping("/{id}/role")
    public String changeRole(@PathVariable Long id, @RequestParam Role role, @AuthenticationPrincipal UserPrincipal admin,
                             RedirectAttributes redirect) {
        return act(id, null, redirect, () -> {
            accountService.changeRole(id, role, admin.getId());
            return "Role changed to " + role.getDisplayName() + ". The user must sign in again.";
        });
    }

    @PostMapping("/{id}/unlock")
    public String unlock(@PathVariable Long id, RedirectAttributes redirect) {
        return act(id, null, redirect, () -> {
            accountService.unlock(id);
            return "Login lock removed.";
        });
    }

    @GetMapping
    public String list(@RequestParam(required = false) Role role,
                       @RequestParam(required = false) AccountStatus status,
                       @RequestParam(required = false) String q,
                       @RequestParam(defaultValue = "created") String sort,
                       @RequestParam(defaultValue = "desc") String dir,
                       @RequestParam(defaultValue = "0") int page,
                       Model model) {
        String sortKey = SORTABLE.containsKey(sort) ? sort : "created";
        Sort.Direction direction = "asc".equalsIgnoreCase(dir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE,
                Sort.by(direction, SORTABLE.get(sortKey)).and(Sort.by(Sort.Direction.DESC, "id")));
        Page<UserView> users = accountService.search(role, status, q, pageable);

        model.addAttribute("users", users);
        model.addAttribute("roles", Role.values());
        model.addAttribute("statuses", AccountStatus.values());
        model.addAttribute("selectedRole", role);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("q", q == null ? "" : q.trim());
        model.addAttribute("sort", sortKey);
        model.addAttribute("dir", direction == Sort.Direction.ASC ? "asc" : "desc");
        model.addAttribute("activeNav", status == AccountStatus.PENDING_APPROVAL ? "pending" : "users");
        return "admin/users";
    }

    @GetMapping("/{id:\\d+}")
    public String detail(@PathVariable Long id, Model model) {
        UserView user = accountService.getUser(id);
        model.addAttribute("user", user);
        model.addAttribute("entity", accountService.entity(id));
        model.addAttribute("profile", user.role() == Role.STUDENT ? profiles.profileOf(id) : null);
        model.addAttribute("roles", Role.values());
        model.addAttribute("history", auditService.forTarget(AuditService.TARGET_USER, id));
        model.addAttribute("activeNav", "users");
        return "admin/user-detail";
    }

    @PostMapping("/{id}/approve")
    public String approve(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin,
                          @RequestParam(required = false) String from, RedirectAttributes redirect) {
        return act(id, from, redirect, () -> {
            UserView user = accountService.approve(id, admin.getId());
            return user.studentId() != null
                    ? user.fullName() + " approved. Student ID: " + user.studentId()
                    : user.fullName() + " approved.";
        });
    }

    @PostMapping("/{id}/reject")
    public String reject(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin,
                         @RequestParam(required = false) String reason,
                         @RequestParam(required = false) String from, RedirectAttributes redirect) {
        return act(id, from, redirect,
                () -> accountService.reject(id, admin.getId(), reason).fullName() + "'s registration was rejected.");
    }

    @PostMapping("/{id}/deactivate")
    public String deactivate(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin,
                             @RequestParam(required = false) String reason,
                             @RequestParam(required = false) String from, RedirectAttributes redirect) {
        return act(id, from, redirect,
                () -> accountService.deactivate(id, admin.getId(), reason).fullName() + " has been deactivated.");
    }

    @PostMapping("/{id}/activate")
    public String activate(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin,
                           @RequestParam(required = false) String from, RedirectAttributes redirect) {
        return act(id, from, redirect,
                () -> accountService.activate(id, admin.getId()).fullName() + " has been re-activated.");
    }

    private String act(Long id, String from, RedirectAttributes redirect, Action action) {
        try {
            redirect.addFlashAttribute("successMessage", action.run());
        } catch (BusinessException ex) {
            redirect.addFlashAttribute("errorMessage", ex.getMessage());
        }
        // Only fixed internal targets: no open redirect.
        return "pending".equals(from)
                ? "redirect:/admin/users?status=PENDING_APPROVAL"
                : "redirect:/admin/users/" + id;
    }

    @FunctionalInterface
    private interface Action {
        String run();
    }
}
