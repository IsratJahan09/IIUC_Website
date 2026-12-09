package com.iiuc.ums.identity.web;

import com.iiuc.ums.identity.dto.EmailForm;
import com.iiuc.ums.identity.dto.NewPasswordForm;
import com.iiuc.ums.identity.dto.OtpForm;
import com.iiuc.ums.identity.service.EmailVerificationService;
import com.iiuc.ums.identity.service.PasswordResetService;
import com.iiuc.ums.identity.service.PasswordResetService.CheckResult;
import com.iiuc.ums.identity.service.PasswordResetService.Outcome;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * Forgot password (email -> OTP -> new password) and email verification links.
 * Responses never reveal whether an email address is registered. The reset page only works with a
 * short-lived "reset ticket" stored in the session after a correct OTP.
 */
@Controller
public class PasswordRecoveryController {

    static final String SESSION_EMAIL = "pwr.email";
    static final String SESSION_TICKET = "pwr.ticket";
    static final int TICKET_MINUTES = 10;

    /** Proof that the OTP was verified, kept server-side in the session. */
    record ResetTicket(Long userId, Instant expiresAt) implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;
    }

    private final PasswordResetService resetService;
    private final EmailVerificationService verificationService;

    public PasswordRecoveryController(PasswordResetService resetService, EmailVerificationService verificationService) {
        this.resetService = resetService;
        this.verificationService = verificationService;
    }

    // ------------------------------------------------------------------ step 1: email

    @GetMapping("/forgot-password")
    public String forgotPage(Model model) {
        model.addAttribute("form", new EmailForm());
        return "auth/forgot-password";
    }

    @PostMapping("/forgot-password")
    public String requestCode(@Valid @ModelAttribute("form") EmailForm form, BindingResult binding,
                              HttpServletRequest request, HttpSession session, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return "auth/forgot-password";
        }
        resetService.requestCode(form.getEmail(), request.getRemoteAddr());
        session.setAttribute(SESSION_EMAIL, form.getEmail().trim());
        session.removeAttribute(SESSION_TICKET);
        redirect.addFlashAttribute("successMessage",
                "If an account exists for that email, we have sent a 6-digit code. It is valid for "
                        + PasswordResetService.OTP_VALID_MINUTES + " minutes.");
        return "redirect:/forgot-password/verify";
    }

    // ------------------------------------------------------------------ step 2: OTP

    @GetMapping("/forgot-password/verify")
    public String verifyPage(HttpSession session, Model model) {
        OtpForm form = new OtpForm();
        form.setEmail((String) session.getAttribute(SESSION_EMAIL));
        model.addAttribute("form", form);
        model.addAttribute("cooldown", PasswordResetService.RESEND_COOLDOWN_SECONDS);
        return "auth/verify-otp";
    }

    @PostMapping("/forgot-password/verify")
    public String verifyCode(@Valid @ModelAttribute("form") OtpForm form, BindingResult binding, HttpSession session,
                             Model model) {
        model.addAttribute("cooldown", PasswordResetService.RESEND_COOLDOWN_SECONDS);
        if (binding.hasErrors()) {
            form.setCode(null);
            return "auth/verify-otp";
        }
        CheckResult result = resetService.checkCode(form.getEmail(), form.getCode());
        if (result.outcome() == Outcome.VALID) {
            session.setAttribute(SESSION_TICKET, new ResetTicket(result.userId(), Instant.now().plusSeconds(TICKET_MINUTES * 60L)));
            return "redirect:/forgot-password/reset";
        }
        String message = result.outcome() == Outcome.WRONG_CODE && result.attemptsLeft() > 0
                ? "That code is not correct. You have " + result.attemptsLeft() + " more tries."
                : "That code is not valid any more (expired, already used or too many wrong tries). Please request a new code.";
        binding.reject("otp", message);
        form.setCode(null); // never echo the code back
        return "auth/verify-otp";
    }

    @PostMapping("/forgot-password/resend")
    public String resend(HttpServletRequest request, HttpSession session, RedirectAttributes redirect) {
        String email = (String) session.getAttribute(SESSION_EMAIL);
        if (email == null) {
            return "redirect:/forgot-password";
        }
        resetService.requestCode(email, request.getRemoteAddr());
        redirect.addFlashAttribute("successMessage",
                "If a new code was allowed, it is on its way. You can request a code once every "
                        + PasswordResetService.RESEND_COOLDOWN_SECONDS + " seconds.");
        return "redirect:/forgot-password/verify";
    }

    // ------------------------------------------------------------------ step 3: new password

    @GetMapping("/forgot-password/reset")
    public String resetPage(HttpSession session, Model model, RedirectAttributes redirect) {
        if (validTicket(session) == null) {
            redirect.addFlashAttribute("errorMessage", "Please verify your code first.");
            return "redirect:/forgot-password";
        }
        model.addAttribute("form", new NewPasswordForm());
        return "auth/reset-password";
    }

    @PostMapping("/forgot-password/reset")
    public String resetPassword(@Valid @ModelAttribute("form") NewPasswordForm form, BindingResult binding,
                                HttpSession session, RedirectAttributes redirect) {
        ResetTicket ticket = validTicket(session);
        if (ticket == null) {
            redirect.addFlashAttribute("errorMessage", "Your reset session expired. Please start again.");
            return "redirect:/forgot-password";
        }
        if (binding.hasErrors()) {
            form.setPassword(null);
            form.setConfirmPassword(null);
            return "auth/reset-password";
        }
        resetService.resetPassword(ticket.userId(), form.getPassword());
        session.removeAttribute(SESSION_TICKET);
        session.removeAttribute(SESSION_EMAIL);
        return "redirect:/login?reset";
    }

    private static ResetTicket validTicket(HttpSession session) {
        Object t = session.getAttribute(SESSION_TICKET);
        if (t instanceof ResetTicket ticket && ticket.expiresAt().isAfter(Instant.now())) {
            return ticket;
        }
        session.removeAttribute(SESSION_TICKET);
        return null;
    }

    // ------------------------------------------------------------------ email verification

    @GetMapping("/verify-email")
    public String verifyEmail(@RequestParam(required = false) String token, Model model) {
        model.addAttribute("verified", verificationService.verify(token));
        return "auth/email-verified";
    }

    @GetMapping("/verify-email/resend")
    public String resendVerificationPage(Model model) {
        model.addAttribute("form", new EmailForm());
        return "auth/resend-verification";
    }

    @PostMapping("/verify-email/resend")
    public String resendVerification(@Valid @ModelAttribute("form") EmailForm form, BindingResult binding,
                                     HttpServletRequest request, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return "auth/resend-verification";
        }
        verificationService.resend(form.getEmail(), request.getRemoteAddr());
        redirect.addFlashAttribute("successMessage",
                "If that email belongs to an unverified account, a new verification link has been sent.");
        return "redirect:/login";
    }
}
