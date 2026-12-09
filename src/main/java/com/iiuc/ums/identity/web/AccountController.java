package com.iiuc.ums.identity.web;

import com.iiuc.ums.identity.dto.ChangePasswordForm;
import com.iiuc.ums.identity.service.UserAccountService;
import com.iiuc.ums.people.service.StudentProfileService;
import com.iiuc.ums.shared.exception.InvalidPasswordException;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.shared.web.Flash;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** "My account" for every role: details, profile photo and password change. */
@Controller
@RequestMapping("/account")
public class AccountController {

    private final UserAccountService accounts;
    private final StudentProfileService profiles;

    public AccountController(UserAccountService accounts, StudentProfileService profiles) {
        this.accounts = accounts;
        this.profiles = profiles;
    }

    @GetMapping
    public String account(@AuthenticationPrincipal UserPrincipal me, Model model) {
        model.addAttribute("user", accounts.entity(me.getId()));
        model.addAttribute("activeNav", "account");
        if (!model.containsAttribute("passwordForm")) {
            model.addAttribute("passwordForm", new ChangePasswordForm());
        }
        return "account/account";
    }

    @PostMapping("/password")
    public String changePassword(@AuthenticationPrincipal UserPrincipal me,
                                 @Valid @ModelAttribute("passwordForm") ChangePasswordForm form, BindingResult binding,
                                 Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                accounts.changePassword(me.getId(), form.getCurrentPassword(), form.getNewPassword());
                redirect.addFlashAttribute("successMessage", "Your password has been changed.");
                return "redirect:/account";
            } catch (InvalidPasswordException ex) {
                binding.reject("password", ex.getMessage());
            }
        }
        form.setCurrentPassword(null);
        form.setNewPassword(null);
        form.setConfirmPassword(null);
        model.addAttribute("user", accounts.entity(me.getId()));
        model.addAttribute("activeNav", "account");
        return "account/account";
    }

    @PostMapping("/photo")
    public String uploadPhoto(@AuthenticationPrincipal UserPrincipal me, @RequestParam("photo") MultipartFile photo,
                              RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            profiles.updatePhoto(me.getId(), photo);
            return "Your profile picture has been updated.";
        });
        return "redirect:/account";
    }
}
