package com.iiuc.ums.identity.web;

import com.iiuc.ums.identity.dto.SetupForm;
import com.iiuc.ums.identity.service.SetupService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.DuplicateEmailException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * First-run setup page for the initial administrator. Disappears (404) once an admin exists.
 */
@Controller
@RequestMapping("/setup")
public class SetupController {

    static final String VIEW = "setup/setup";

    private final SetupService setupService;

    public SetupController(SetupService setupService) {
        this.setupService = setupService;
    }

    @GetMapping
    public String setupPage(Model model) {
        requireOpen();
        model.addAttribute("form", new SetupForm());
        model.addAttribute("tokenConfigured", setupService.isTokenConfigured());
        return VIEW;
    }

    @PostMapping
    public String createAdmin(@Valid @ModelAttribute("form") SetupForm form, BindingResult binding, Model model) {
        requireOpen();
        model.addAttribute("tokenConfigured", setupService.isTokenConfigured());
        if (!binding.hasErrors()) {
            try {
                setupService.createFirstAdmin(form.getSetupToken(), form.getFullName(), form.getEmail(),
                        form.getPassword());
                return "redirect:/login?setup";
            } catch (DuplicateEmailException ex) {
                binding.rejectValue("email", "duplicate", ex.getMessage());
            } catch (BusinessException ex) {
                binding.reject("setup", ex.getMessage());
            }
        }
        form.clearPasswords();
        return VIEW;
    }

    private void requireOpen() {
        if (!setupService.isSetupOpen()) {
            throw new ResourceNotFoundException("Setup is complete");
        }
    }
}
