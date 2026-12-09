package com.iiuc.ums.contact.web;

import com.iiuc.ums.communication.dto.ContactForm;
import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.home.service.HomeContentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Public contact page with a message form; messages are handled by the office at /office/messages. */
@Controller
public class ContactController {

    private final HomeContentService content;
    private final CommunicationService communication;

    public ContactController(HomeContentService content, CommunicationService communication) {
        this.content = content;
        this.communication = communication;
    }

    @GetMapping("/contact")
    public String contact(Model model) {
        model.addAttribute("activeNav", "contact");
        model.addAttribute("faculties", content.faculties());
        if (!model.containsAttribute("contactForm")) {
            model.addAttribute("contactForm", new ContactForm());
        }
        return "contact/contact";
    }

    @PostMapping("/contact")
    public String send(@Valid @ModelAttribute("contactForm") ContactForm form, BindingResult binding,
                       HttpServletRequest request, Model model, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            return contact(model);
        }
        if (communication.submitContact(form, request.getRemoteAddr())) {
            redirect.addFlashAttribute("successMessage", "Thank you. Your message has been sent to the university office.");
        } else {
            redirect.addFlashAttribute("errorMessage", "Too many messages from your network. Please try again later.");
        }
        return "redirect:/contact#message";
    }
}
