package com.iiuc.ums.admin.web;

import com.iiuc.ums.communication.dto.CalendarForm;
import com.iiuc.ums.communication.dto.NoticeForm;
import com.iiuc.ums.communication.entity.CalendarEvent;
import com.iiuc.ums.communication.entity.Notice;
import com.iiuc.ums.communication.entity.NoticeAudience;
import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.settings.service.SettingsService;
import com.iiuc.ums.shared.audit.AuditService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.Map;

/** Admin: university announcements, academic calendar, system settings and the audit log. */
@Controller
@RequestMapping("/admin")
public class AdminContentController {

    private final CommunicationService communication;
    private final SettingsService settings;
    private final AuditService audit;

    public AdminContentController(CommunicationService communication, SettingsService settings, AuditService audit) {
        this.communication = communication;
        this.settings = settings;
        this.audit = audit;
    }

    // ------------------------------------------------------------------ notices

    @GetMapping("/notices")
    public String notices(Model model) {
        model.addAttribute("notices", communication.allNotices());
        if (!model.containsAttribute("form")) {
            NoticeForm f = new NoticeForm();
            f.setPublished(true);
            f.setAudience(NoticeAudience.ALL);
            f.setCategory("General");
            model.addAttribute("form", f);
        }
        model.addAttribute("audiences", NoticeAudience.values());
        model.addAttribute("activeNav", "notices");
        return "admin/notices";
    }

    @GetMapping("/notices/{id}/edit")
    public String editNotice(@PathVariable Long id, Model model) {
        Notice n = communication.notice(id);
        NoticeForm f = new NoticeForm();
        f.setTitle(n.getTitle());
        f.setBody(n.getBody());
        f.setCategory(n.getCategory());
        f.setAudience(n.getAudience());
        f.setPublished(n.isPublished());
        model.addAttribute("form", f);
        model.addAttribute("editId", id);
        return notices(model);
    }

    @PostMapping({"/notices", "/notices/{id}"})
    public String saveNotice(@PathVariable(required = false) Long id, @Valid @ModelAttribute("form") NoticeForm form,
                             BindingResult binding, @AuthenticationPrincipal UserPrincipal me, Model model,
                             RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            communication.saveNotice(id, form, me.getId());
            redirect.addFlashAttribute("successMessage", form.isPublished() ? "Announcement published." : "Announcement saved as draft.");
            return "redirect:/admin/notices";
        }
        model.addAttribute("editId", id);
        return notices(model);
    }

    @PostMapping("/notices/{id}/delete")
    public String deleteNotice(@PathVariable Long id, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            communication.deleteNotice(id);
            return "Announcement deleted.";
        });
        return "redirect:/admin/notices";
    }

    // ------------------------------------------------------------------ calendar

    @GetMapping("/calendar")
    public String calendar(Model model) {
        model.addAttribute("events", communication.calendar());
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new CalendarForm());
        }
        model.addAttribute("activeNav", "calendar");
        return "admin/calendar";
    }

    @GetMapping("/calendar/{id}/edit")
    public String editEvent(@PathVariable Long id, Model model) {
        CalendarEvent e = communication.calendar().stream().filter(x -> x.getId().equals(id)).findFirst()
                .orElseThrow(() -> new com.iiuc.ums.shared.exception.ResourceNotFoundException("Event not found"));
        CalendarForm f = new CalendarForm();
        f.setTitle(e.getTitle());
        f.setStartDate(e.getStartDate());
        f.setEndDate(e.getEndDate());
        f.setCategory(e.getCategory());
        f.setDescription(e.getDescription());
        model.addAttribute("form", f);
        model.addAttribute("editId", id);
        return calendar(model);
    }

    @PostMapping({"/calendar", "/calendar/{id}"})
    public String saveEvent(@PathVariable(required = false) Long id, @Valid @ModelAttribute("form") CalendarForm form,
                            BindingResult binding, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                communication.saveEvent(id, form);
                redirect.addFlashAttribute("successMessage", "Calendar entry saved.");
                return "redirect:/admin/calendar";
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        model.addAttribute("editId", id);
        return calendar(model);
    }

    @PostMapping("/calendar/{id}/delete")
    public String deleteEvent(@PathVariable Long id, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            communication.deleteEvent(id);
            return "Calendar entry deleted.";
        });
        return "redirect:/admin/calendar";
    }

    // ------------------------------------------------------------------ settings & audit

    @GetMapping("/settings")
    public String settings(Model model) {
        model.addAttribute("settings", settings.all());
        model.addAttribute("activeNav", "settings");
        return "admin/settings";
    }

    @PostMapping("/settings")
    public String saveSettings(@RequestParam Map<String, String> params, RedirectAttributes redirect) {
        Map<String, String> values = new HashMap<>();
        params.forEach((k, v) -> {
            if (k.startsWith("setting.")) {
                values.put(k.substring("setting.".length()), v);
            }
        });
        Flash.attempt(redirect, () -> {
            settings.update(values);
            return "Settings saved.";
        });
        return "redirect:/admin/settings";
    }

    @GetMapping("/audit")
    public String audit(Model model) {
        model.addAttribute("entries", audit.latest(200));
        model.addAttribute("activeNav", "audit");
        return "admin/audit";
    }
}
