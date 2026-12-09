package com.iiuc.ums.status.web;

import com.iiuc.ums.status.dto.StatusReport;
import com.iiuc.ums.status.service.StatusService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Health / status endpoints.
 * <ul>
 *   <li>{@code GET /status} - human-readable page (always HTTP 200)</li>
 *   <li>{@code GET /api/status} - JSON for scripts and monitoring (HTTP 200 when UP, 503 when DEGRADED)</li>
 * </ul>
 */
@Controller
public class StatusController {

    private final StatusService statusService;

    public StatusController(StatusService statusService) {
        this.statusService = statusService;
    }

    @GetMapping("/status")
    public String statusPage(Model model) {
        model.addAttribute("activeNav", "status");
        model.addAttribute("report", statusService.currentStatus());
        return "status/status";
    }

    @GetMapping(value = "/api/status", produces = "application/json")
    @ResponseBody
    public ResponseEntity<StatusReport> statusJson() {
        StatusReport report = statusService.currentStatus();
        HttpStatus httpStatus = report.isUp() ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(httpStatus).body(report);
    }
}
