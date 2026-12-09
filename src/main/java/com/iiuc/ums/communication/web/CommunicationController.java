package com.iiuc.ums.communication.web;

import com.iiuc.ums.communication.dto.TicketForm;
import com.iiuc.ums.communication.entity.SupportTicket;
import com.iiuc.ums.communication.entity.TicketStatus;
import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.communication.service.NotificationService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.shared.web.Flash;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Pages every signed-in user has: notifications, notice board, calendar, directory and help desk. */
@Controller
public class CommunicationController {

    private final NotificationService notifications;
    private final CommunicationService communication;

    public CommunicationController(NotificationService notifications, CommunicationService communication) {
        this.notifications = notifications;
        this.communication = communication;
    }

    // ------------------------------------------------------------------ notifications

    @GetMapping("/notifications")
    public String notifications(@AuthenticationPrincipal UserPrincipal me, @RequestParam(defaultValue = "0") int page,
                                Model model) {
        model.addAttribute("page", notifications.list(me.getId(), Math.max(page, 0)));
        model.addAttribute("activeNav", "notifications");
        return "communication/notifications";
    }

    /** Marks the notification read and follows its link (only internal paths are ever stored). */
    @PostMapping("/notifications/{id}/open")
    public String open(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id) {
        String link = notifications.open(id, me.getId());
        return "redirect:" + (link != null && link.startsWith("/") && !link.startsWith("//") ? link : "/notifications");
    }

    @PostMapping("/notifications/read-all")
    public String readAll(@AuthenticationPrincipal UserPrincipal me, RedirectAttributes redirect) {
        notifications.markAllRead(me.getId());
        redirect.addFlashAttribute("successMessage", "All notifications marked as read.");
        return "redirect:/notifications";
    }

    // ------------------------------------------------------------------ notices, calendar, directory

    @GetMapping("/notices")
    public String notices(@AuthenticationPrincipal UserPrincipal me, Model model) {
        model.addAttribute("notices", communication.noticesFor(me.getRole()));
        model.addAttribute("activeNav", "notices-board");
        return "communication/notices";
    }

    @GetMapping("/calendar")
    public String calendar(Model model) {
        model.addAttribute("events", communication.calendar());
        model.addAttribute("activeNav", "calendar-view");
        return "communication/calendar";
    }

    @GetMapping("/directory")
    public String directory(Model model) {
        model.addAttribute("people", communication.directory());
        model.addAttribute("activeNav", "directory");
        return "communication/directory";
    }

    // ------------------------------------------------------------------ help desk

    @GetMapping("/support")
    public String support(@AuthenticationPrincipal UserPrincipal me, @RequestParam(defaultValue = "false") boolean all,
                          Model model) {
        boolean staff = CommunicationService.isSupportStaff(me);
        model.addAttribute("supportStaff", staff);
        model.addAttribute("showAll", all);
        model.addAttribute("tickets", staff ? (all ? communication.allTickets() : communication.openTickets())
                : communication.ticketsOf(me.getId()));
        model.addAttribute("myTickets", communication.ticketsOf(me.getId()));
        model.addAttribute("categories", CommunicationService.TICKET_CATEGORIES);
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new TicketForm());
        }
        model.addAttribute("activeNav", "support");
        return "communication/support";
    }

    @PostMapping("/support")
    public String openTicket(@AuthenticationPrincipal UserPrincipal me, @Valid @ModelAttribute("form") TicketForm form,
                             BindingResult binding, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                SupportTicket t = communication.openTicket(me, form);
                redirect.addFlashAttribute("successMessage", "Ticket " + t.getTicketNo() + " opened. The help desk will reply here.");
                return "redirect:/support/" + t.getId();
            } catch (BusinessException ex) {
                binding.reject("open", ex.getMessage());
            }
        }
        return support(me, false, model);
    }

    @GetMapping("/support/{id}")
    public String ticket(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id, Model model) {
        model.addAttribute("ticket", communication.ticket(id, me));
        model.addAttribute("messages", communication.messagesOf(id));
        model.addAttribute("supportStaff", CommunicationService.isSupportStaff(me));
        model.addAttribute("statuses", TicketStatus.values());
        model.addAttribute("activeNav", "support");
        return "communication/ticket";
    }

    @PostMapping("/support/{id}/reply")
    public String reply(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id, @RequestParam String body,
                        RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            communication.reply(id, me, body);
            return "Reply sent.";
        });
        return "redirect:/support/" + id;
    }

    @PostMapping("/support/{id}/status")
    public String status(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id, @RequestParam TicketStatus status,
                         RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            communication.changeStatus(id, me, status);
            return "Ticket status updated.";
        });
        return "redirect:/support/" + id;
    }
}
