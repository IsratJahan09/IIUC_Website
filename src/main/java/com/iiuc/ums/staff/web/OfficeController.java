package com.iiuc.ums.staff.web;

import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.academics.service.AcademicService;
import com.iiuc.ums.communication.service.CommunicationService;
import com.iiuc.ums.enrollment.service.OfferingService;
import com.iiuc.ums.finance.dto.FeeForm;
import com.iiuc.ums.finance.dto.WaiverForm;
import com.iiuc.ums.finance.entity.FeeType;
import com.iiuc.ums.finance.entity.Invoice;
import com.iiuc.ums.finance.entity.Payment;
import com.iiuc.ums.finance.service.FinanceService;
import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.service.UserAccountService;
import com.iiuc.ums.reports.service.ReportService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.shared.web.Downloads;
import com.iiuc.ums.shared.web.Flash;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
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

import java.time.LocalDate;
import java.util.List;

/**
 * Office pages shared by ADMIN and STAFF (secured as /office/** in SecurityConfig):
 * student records, fees, invoices, payment verification, receipts, reports and contact messages.
 */
@Controller
@RequestMapping("/office")
public class OfficeController {

    private final FinanceService finance;
    private final AcademicService academics;
    private final OfferingService offerings;
    private final ReportService reports;
    private final CommunicationService communication;
    private final UserAccountService accounts;

    public OfficeController(FinanceService finance, AcademicService academics, OfferingService offerings,
                            ReportService reports, CommunicationService communication, UserAccountService accounts) {
        this.finance = finance;
        this.academics = academics;
        this.offerings = offerings;
        this.reports = reports;
        this.communication = communication;
        this.accounts = accounts;
    }

    private Semester chosenSemester(Long semesterId) {
        if (semesterId != null) {
            return academics.semester(semesterId);
        }
        return academics.currentSemester().orElseGet(() -> academics.semesters().stream().findFirst().orElse(null));
    }

    // ------------------------------------------------------------------ students

    @GetMapping("/students")
    public String students(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", accounts.search(Role.STUDENT, AccountStatus.ACTIVE, q,
                PageRequest.of(Math.max(page, 0), 25, Sort.by("fullName"))));
        model.addAttribute("q", q == null ? "" : q);
        model.addAttribute("activeNav", "students");
        return "office/students";
    }

    // ------------------------------------------------------------------ fees & waivers

    @GetMapping("/fees")
    public String fees(Model model) {
        model.addAttribute("fees", finance.feeStructures());
        model.addAttribute("waivers", finance.allWaivers());
        model.addAttribute("programs", academics.programs());
        model.addAttribute("semesters", academics.semesters());
        model.addAttribute("feeTypes", FeeType.values());
        if (!model.containsAttribute("feeForm")) {
            model.addAttribute("feeForm", new FeeForm());
        }
        if (!model.containsAttribute("waiverForm")) {
            model.addAttribute("waiverForm", new WaiverForm());
        }
        model.addAttribute("activeNav", "fees");
        return "office/fees";
    }

    @PostMapping("/fees")
    public String saveFee(@Valid @ModelAttribute("feeForm") FeeForm form, BindingResult binding, Model model,
                          RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                finance.saveFee(form);
                redirect.addFlashAttribute("successMessage", "Fee saved.");
                return "redirect:/office/fees";
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        return fees(model);
    }

    @PostMapping("/fees/{id}/toggle")
    public String toggleFee(@PathVariable Long id, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            finance.toggleFee(id);
            return "Fee updated.";
        });
        return "redirect:/office/fees";
    }

    @PostMapping("/waivers")
    public String addWaiver(@Valid @ModelAttribute("waiverForm") WaiverForm form, BindingResult binding,
                            @AuthenticationPrincipal UserPrincipal me, Model model, RedirectAttributes redirect) {
        if (!binding.hasErrors()) {
            try {
                finance.addWaiver(form, me.getId());
                redirect.addFlashAttribute("successMessage", "Waiver recorded. Regenerate invoices to apply it.");
                return "redirect:/office/fees";
            } catch (BusinessException ex) {
                binding.reject("save", ex.getMessage());
            }
        }
        return fees(model);
    }

    // ------------------------------------------------------------------ invoices

    @GetMapping("/invoices")
    public String invoices(@RequestParam(required = false) Long semesterId, Model model) {
        Semester semester = chosenSemester(semesterId);
        model.addAttribute("semester", semester);
        model.addAttribute("semesters", academics.semesters());
        model.addAttribute("invoices", semester == null ? List.of() : finance.invoicesForSemester(semester.getId()));
        model.addAttribute("summary", finance.summary());
        model.addAttribute("activeNav", "invoices");
        return "office/invoices";
    }

    @PostMapping("/invoices/generate")
    public String generate(@RequestParam Long semesterId, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            FinanceService.GenerationResult r = finance.generateInvoices(semesterId);
            return "Invoices generated: " + r.created() + " new, " + r.updated() + " updated, "
                    + r.skipped() + " skipped (already have payments).";
        });
        return "redirect:/office/invoices?semesterId=" + semesterId;
    }

    @GetMapping("/invoices/{id}")
    public String invoice(@PathVariable Long id, Model model) {
        Invoice inv = finance.invoice(id);
        model.addAttribute("invoice", inv);
        model.addAttribute("lines", finance.linesOf(id));
        model.addAttribute("payments", finance.paymentsOf(inv.getStudent().getId()).stream()
                .filter(p -> p.getInvoice().getId().equals(id)).toList());
        model.addAttribute("activeNav", "invoices");
        return "office/invoice";
    }

    // ------------------------------------------------------------------ payments

    @GetMapping("/payments")
    public String payments(Model model) {
        model.addAttribute("pending", finance.pendingPayments());
        model.addAttribute("recent", finance.recentPayments());
        model.addAttribute("activeNav", "payments");
        return "office/payments";
    }

    @PostMapping("/payments/{id}/verify")
    public String verify(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal me, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            Payment p = finance.verify(id, me.getId());
            return "Payment verified. Receipt " + p.getReceiptNo() + " issued.";
        });
        return "redirect:/office/payments";
    }

    @PostMapping("/payments/{id}/reject")
    public String reject(@PathVariable Long id, @RequestParam(required = false) String reason,
                         @AuthenticationPrincipal UserPrincipal me, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            finance.reject(id, me.getId(), reason);
            return "Payment rejected. The student has been notified.";
        });
        return "redirect:/office/payments";
    }

    @GetMapping("/payments/{id}/receipt")
    public String receipt(@PathVariable Long id, Model model) {
        model.addAttribute("payment", finance.payment(id));
        return "finance/receipt";
    }

    // ------------------------------------------------------------------ reports

    @GetMapping("/reports")
    public String reports(@RequestParam(required = false) String type, @RequestParam(required = false) Long semesterId,
                          @RequestParam(required = false) Long offeringId, Model model) {
        Semester semester = chosenSemester(semesterId);
        model.addAttribute("types", ReportService.TYPES);
        model.addAttribute("type", type);
        model.addAttribute("semester", semester);
        model.addAttribute("semesters", academics.semesters());
        model.addAttribute("offerings", semester == null ? List.of() : offerings.bySemester(semester.getId()));
        model.addAttribute("offeringId", offeringId);
        if (type != null && ReportService.TYPES.containsKey(type)) {
            try {
                model.addAttribute("report", reports.build(type, semester == null ? null : semester.getId(), offeringId));
            } catch (BusinessException ex) {
                model.addAttribute("errorMessage", ex.getMessage());
            }
        }
        model.addAttribute("today", LocalDate.now());
        model.addAttribute("activeNav", "reports");
        return "office/reports";
    }

    @GetMapping("/reports/export")
    public ResponseEntity<byte[]> export(@RequestParam String type, @RequestParam(required = false) Long semesterId,
                                         @RequestParam(required = false) Long offeringId) {
        if (!ReportService.TYPES.containsKey(type)) {
            throw new BusinessException("Unknown report.");
        }
        Semester semester = chosenSemester(semesterId);
        ReportService.Report report = reports.build(type, semester == null ? null : semester.getId(), offeringId);
        return Downloads.excel(reports.toExcel(report), "report-" + type + "-" + LocalDate.now() + ".xlsx");
    }

    // ------------------------------------------------------------------ contact messages

    @GetMapping("/messages")
    public String messages(Model model) {
        model.addAttribute("messages", communication.contactMessages());
        model.addAttribute("activeNav", "messages");
        return "office/messages";
    }

    @PostMapping("/messages/{id}/handled")
    public String handled(@PathVariable Long id, RedirectAttributes redirect) {
        Flash.attempt(redirect, () -> {
            communication.markContactHandled(id);
            return "Marked as handled.";
        });
        return "redirect:/office/messages";
    }
}
