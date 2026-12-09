package com.iiuc.ums.dashboard.web;

import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.dashboard.service.DashboardService;
import com.iiuc.ums.finance.service.FinanceService;
import com.iiuc.ums.identity.service.UserAccountService;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.security.UserPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Admin and staff dashboards (student and instructor dashboards live in their own controllers).
 * URL prefixes are restricted to their role in SecurityConfig.
 */
@Controller
public class DashboardController {

    private final UserAccountService accountService;
    private final AuditService auditService;
    private final DashboardService dashboard;
    private final FinanceService finance;
    private final CommunicationService communication;

    public DashboardController(UserAccountService accountService, AuditService auditService, DashboardService dashboard,
                               FinanceService finance, CommunicationService communication) {
        this.accountService = accountService;
        this.auditService = auditService;
        this.dashboard = dashboard;
        this.finance = finance;
        this.communication = communication;
    }

    /** "/dashboard" sends everyone to their own role's dashboard. */
    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal UserPrincipal principal) {
        return "redirect:" + principal.getRole().getDashboardPath();
    }

    @GetMapping("/admin/dashboard")
    public String admin(@AuthenticationPrincipal UserPrincipal principal, Model model) {
        common(principal, model);
        model.addAttribute("stats", dashboard.adminStats());
        model.addAttribute("semester", dashboard.currentSemester().orElse(null));
        model.addAttribute("recentActivity", auditService.recent());
        model.addAttribute("notices", communication.latestNoticesFor(principal.getRole()));
        return "dashboard/admin";
    }

    @GetMapping("/staff/dashboard")
    public String staff(@AuthenticationPrincipal UserPrincipal principal, Model model) {
        common(principal, model);
        model.addAttribute("summary", finance.summary());
        model.addAttribute("pendingPayments", finance.pendingPayments());
        model.addAttribute("openTickets", communication.openTickets());
        model.addAttribute("unreadContact", communication.unhandledContactCount());
        model.addAttribute("notices", communication.latestNoticesFor(principal.getRole()));
        return "dashboard/staff";
    }

    @GetMapping("/access-denied")
    public String accessDenied(HttpServletResponse response) {
        response.setStatus(HttpStatus.FORBIDDEN.value());
        return "error/403";
    }

    private void common(UserPrincipal principal, Model model) {
        model.addAttribute("me", accountService.getUser(principal.getId()));
        model.addAttribute("activeNav", "dashboard");
    }
}
