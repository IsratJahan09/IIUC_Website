package com.iiuc.ums.finance.service;

import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.academics.service.AcademicService;
import com.iiuc.ums.communication.service.NotificationService;
import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.entity.EnrollmentStatus;
import com.iiuc.ums.enrollment.repository.EnrollmentRepository;
import com.iiuc.ums.enrollment.service.EnrollmentService;
import com.iiuc.ums.finance.dto.FeeForm;
import com.iiuc.ums.finance.dto.PaymentForm;
import com.iiuc.ums.finance.dto.WaiverForm;
import com.iiuc.ums.finance.entity.FeeStructure;
import com.iiuc.ums.finance.entity.FeeType;
import com.iiuc.ums.finance.entity.Invoice;
import com.iiuc.ums.finance.entity.InvoiceLine;
import com.iiuc.ums.finance.entity.InvoiceStatus;
import com.iiuc.ums.finance.entity.Payment;
import com.iiuc.ums.finance.entity.PaymentStatus;
import com.iiuc.ums.finance.entity.Waiver;
import com.iiuc.ums.finance.repository.FeeStructureRepository;
import com.iiuc.ums.finance.repository.InvoiceLineRepository;
import com.iiuc.ums.finance.repository.InvoiceRepository;
import com.iiuc.ums.finance.repository.PaymentRepository;
import com.iiuc.ums.finance.repository.WaiverRepository;
import com.iiuc.ums.academics.entity.CourseType;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.people.entity.StudentProfile;
import com.iiuc.ums.people.repository.StudentProfileRepository;
import com.iiuc.ums.settings.service.SettingsService;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.mail.EmailMessage;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Fees, waivers, invoices and the manual payment workflow.
 * <p>
 * A student submits a payment with a transaction reference -> PENDING_VERIFICATION. Only finance staff
 * or an admin can VERIFY or REJECT it. Verification locks the payment and invoice rows, so the same
 * payment can never be processed twice; a (method, reference) pair can only be used once.
 * The invoice's "paid" amount is always recalculated from VERIFIED payments.
 */
@Service
@Transactional(readOnly = true)
public class FinanceService {

    /** Totals for dashboards and reports. */
    public record Summary(BigDecimal collected, BigDecimal outstanding, long pendingVerifications) {
    }

    /** Result of invoice generation. */
    public record GenerationResult(int created, int updated, int skipped) {
    }

    private final FeeStructureRepository fees;
    private final WaiverRepository waivers;
    private final InvoiceRepository invoices;
    private final InvoiceLineRepository lines;
    private final PaymentRepository payments;
    private final EnrollmentRepository enrollmentRepository;
    private final EnrollmentService enrollmentService;
    private final StudentProfileRepository profiles;
    private final UserRepository users;
    private final AcademicService academics;
    private final SettingsService settings;
    private final NotificationService notifications;
    private final ApplicationEventPublisher events;
    private final AuditService audit;
    private final Clock clock;

    public FinanceService(FeeStructureRepository fees, WaiverRepository waivers, InvoiceRepository invoices,
                          InvoiceLineRepository lines, PaymentRepository payments,
                          EnrollmentRepository enrollmentRepository, EnrollmentService enrollmentService,
                          StudentProfileRepository profiles, UserRepository users, AcademicService academics,
                          SettingsService settings, NotificationService notifications,
                          ApplicationEventPublisher events, AuditService audit, Clock clock) {
        this.fees = fees;
        this.waivers = waivers;
        this.invoices = invoices;
        this.lines = lines;
        this.payments = payments;
        this.enrollmentRepository = enrollmentRepository;
        this.enrollmentService = enrollmentService;
        this.profiles = profiles;
        this.users = users;
        this.academics = academics;
        this.settings = settings;
        this.notifications = notifications;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ fee structure

    public List<FeeStructure> feeStructures() {
        return fees.findAllByOrderByProgramCodeAscFeeTypeAsc();
    }

    @Transactional
    public void saveFee(FeeForm f) {
        FeeStructure fee = fees.findAllByOrderByProgramCodeAscFeeTypeAsc().stream()
                .filter(x -> x.getProgram().getId().equals(f.getProgramId()) && x.getFeeType() == f.getFeeType()
                        && x.getLabel().equalsIgnoreCase(f.getLabel().trim()))
                .findFirst().orElseGet(FeeStructure::new);
        boolean isNew = fee.getId() == null;
        fee.setProgram(academics.program(f.getProgramId()));
        fee.setFeeType(f.getFeeType());
        fee.setLabel(f.getLabel().trim());
        fee.setAmount(f.getAmount().setScale(2, RoundingMode.HALF_UP));
        fee.setActive(true);
        fees.save(fee);
        audit.record(isNew ? "CREATE_FEE" : "UPDATE_FEE", "FEE", fee.getId(),
                fee.getProgram().getCode() + " " + fee.getFeeType() + " " + fee.getLabel() + " = " + fee.getAmount());
    }

    @Transactional
    public void toggleFee(Long feeId) {
        FeeStructure fee = fees.findById(feeId).orElseThrow(() -> new ResourceNotFoundException("Fee not found"));
        fee.setActive(!fee.isActive());
        audit.record(fee.isActive() ? "ENABLE_FEE" : "DISABLE_FEE", "FEE", feeId, fee.getLabel());
    }

    // ------------------------------------------------------------------ waivers

    public List<Waiver> allWaivers() {
        return waivers.findAllByOrderByCreatedAtDesc();
    }

    public List<Waiver> waiversOf(Long studentId) {
        return waivers.findByStudentIdOrderByCreatedAtDesc(studentId);
    }

    @Transactional
    public void addWaiver(WaiverForm f, Long approverId) {
        User student = users.findByStudentIdIgnoreCase(f.getStudentCode().trim())
                .filter(u -> u.getRole() == Role.STUDENT)
                .orElseThrow(() -> new BusinessException("No student with ID " + f.getStudentCode().trim() + "."));
        Semester semester = academics.semester(f.getSemesterId());
        if (waivers.findByStudentIdAndSemesterId(student.getId(), semester.getId()).isPresent()) {
            throw new BusinessException("This student already has a waiver for " + semester.getName() + ".");
        }
        Waiver w = new Waiver();
        w.setStudent(student);
        w.setSemester(semester);
        w.setWaiverType(f.getWaiverType().trim().toUpperCase(Locale.ROOT));
        w.setPercent(f.getPercent());
        w.setReason(f.getReason() == null || f.getReason().isBlank() ? null : f.getReason().trim());
        w.setApprovedBy(approverId);
        waivers.save(w);
        audit.record("ADD_WAIVER", "USER", student.getId(), semester.getName() + " " + f.getPercent() + "%");
        notifications.notify(student.getId(), "Waiver approved: " + f.getPercent().stripTrailingZeros().toPlainString() + "%",
                semester.getName() + " tuition", "/student/fees");
    }

    // ------------------------------------------------------------------ invoices

    public List<Invoice> invoicesOf(Long studentId) {
        return invoices.findByStudentIdOrderByCreatedAtDesc(studentId);
    }

    public List<Invoice> invoicesForSemester(Long semesterId) {
        return invoices.findBySemesterIdOrderByInvoiceNoAsc(semesterId);
    }

    public List<Invoice> outstandingInvoices() {
        return invoices.findByStatusInOrderByDueDateAsc(EnumSet.of(InvoiceStatus.UNPAID, InvoiceStatus.PARTIAL));
    }

    public Invoice invoice(Long id) {
        return invoices.findById(id).orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
    }

    public List<InvoiceLine> linesOf(Long invoiceId) {
        return lines.findByInvoiceIdOrderByIdAsc(invoiceId);
    }

    /**
     * Creates (or refreshes) the invoice of every student enrolled in the semester, from the program's
     * active fee rates and the student's enrolled credits. Invoices that already have payments are left
     * unchanged, so recorded money is never recalculated behind anyone's back.
     */
    @Transactional
    public GenerationResult generateInvoices(Long semesterId) {
        Semester semester = academics.semester(semesterId);
        int created = 0;
        int updated = 0;
        int skipped = 0;
        for (Long studentId : enrollmentRepository.findStudentIdsBySemester(semesterId, EnrollmentStatus.ENROLLED)) {
            StudentProfile profile = profiles.findByUserId(studentId).orElse(null);
            if (profile == null || profile.getProgram() == null) {
                skipped++;
                continue;
            }
            Invoice inv = invoices.findByStudentIdAndSemesterId(studentId, semesterId).orElse(null);
            if (inv != null && (inv.getPaid().signum() > 0 || payments.existsByInvoiceIdAndStatus(inv.getId(), PaymentStatus.PENDING_VERIFICATION))) {
                skipped++;
                continue;
            }
            boolean isNew = inv == null;
            boolean firstInvoice = invoices.findByStudentIdOrderByCreatedAtDesc(studentId).stream()
                    .noneMatch(i -> !i.getSemester().getId().equals(semesterId));
            if (isNew) {
                inv = new Invoice();
                inv.setStudent(profile.getUser());
                inv.setSemester(semester);
                inv.setInvoiceNo("INV-" + semesterId + "-" + profile.getUser().getStudentId());
                inv.setPaid(BigDecimal.ZERO);
            } else {
                lines.deleteByInvoiceId(inv.getId());
            }
            List<Enrollment> enrolled = enrollmentService.enrollmentsOf(studentId, semesterId);
            BigDecimal credits = enrollmentService.credits(enrolled);
            long labCourses = enrolled.stream().filter(e -> e.getOffering().getCourse().getCourseType() == CourseType.LAB).count();
            List<FeeStructure> rates = fees.findByProgramIdAndActiveTrue(profile.getProgram().getId());

            BigDecimal tuition = BigDecimal.ZERO;
            BigDecimal gross = BigDecimal.ZERO;
            inv.setGross(BigDecimal.ZERO);
            inv.setDiscount(BigDecimal.ZERO);
            inv.setPayable(BigDecimal.ZERO);
            inv.setDueDate(LocalDate.now(clock).plusDays(settings.getInt(SettingsService.INVOICE_DUE_DAYS)));
            inv.setStatus(InvoiceStatus.UNPAID);
            Invoice saved = invoices.save(inv);
            for (FeeStructure rate : rates) {
                BigDecimal amount = switch (rate.getFeeType()) {
                    case TUITION_PER_CREDIT -> rate.getAmount().multiply(credits);
                    case LAB_PER_COURSE -> rate.getAmount().multiply(BigDecimal.valueOf(labCourses));
                    case ADMISSION -> firstInvoice ? rate.getAmount() : BigDecimal.ZERO;
                    case SEMESTER_FEE, OTHER -> rate.getAmount();
                };
                if (amount.signum() == 0) {
                    continue;
                }
                amount = amount.setScale(2, RoundingMode.HALF_UP);
                String description = rate.getLabel() + switch (rate.getFeeType()) {
                    case TUITION_PER_CREDIT -> " (" + credits.stripTrailingZeros().toPlainString() + " credits x " + rate.getAmount() + ")";
                    case LAB_PER_COURSE -> " (" + labCourses + " lab courses x " + rate.getAmount() + ")";
                    default -> "";
                };
                addLine(saved, description, amount);
                gross = gross.add(amount);
                if (rate.getFeeType() == FeeType.TUITION_PER_CREDIT) {
                    tuition = tuition.add(amount);
                }
            }
            final BigDecimal tuitionTotal = tuition;
            BigDecimal discount = waivers.findByStudentIdAndSemesterId(studentId, semesterId)
                    .map(w -> tuitionTotal.multiply(w.getPercent()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP))
                    .orElse(BigDecimal.ZERO);
            if (discount.signum() > 0) {
                addLine(saved, "Waiver / scholarship on tuition", discount.negate());
            }
            saved.setGross(gross);
            saved.setDiscount(discount);
            saved.setPayable(gross.subtract(discount).max(BigDecimal.ZERO));
            if (isNew) {
                created++;
                notifications.notify(studentId, "Invoice for " + semester.getName(),
                        "Payable: BDT " + saved.getPayable() + ", due " + saved.getDueDate(), "/student/fees");
            } else {
                updated++;
            }
        }
        audit.record("GENERATE_INVOICES", "SEMESTER", semesterId, created + " created, " + updated + " updated, " + skipped + " skipped");
        return new GenerationResult(created, updated, skipped);
    }

    private void addLine(Invoice invoice, String description, BigDecimal amount) {
        InvoiceLine line = new InvoiceLine();
        line.setInvoice(invoice);
        line.setDescription(description.length() > 200 ? description.substring(0, 200) : description);
        line.setAmount(amount);
        lines.save(line);
    }

    // ------------------------------------------------------------------ payments

    public List<Payment> paymentsOf(Long studentId) {
        return payments.findByStudentIdOrderBySubmittedAtDesc(studentId);
    }

    public List<Payment> pendingPayments() {
        return payments.findByStatusOrderBySubmittedAtAsc(PaymentStatus.PENDING_VERIFICATION);
    }

    public List<Payment> recentPayments() {
        return payments.findTop20ByOrderBySubmittedAtDesc();
    }

    public Payment payment(Long id) {
        return payments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
    }

    /** What the student still owes on an invoice, minus payments already waiting for verification. */
    public BigDecimal payableNow(Invoice invoice) {
        BigDecimal pending = payments.findByInvoiceIdOrderBySubmittedAtDesc(invoice.getId()).stream()
                .filter(p -> p.getStatus() == PaymentStatus.PENDING_VERIFICATION)
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return invoice.getPayable().subtract(invoice.getPaid()).subtract(pending).max(BigDecimal.ZERO);
    }

    /** Student reports a payment made by bKash/Nagad/Rocket/bank/cash. It counts only after staff verify it. */
    @Transactional
    public Payment submitPayment(Long studentId, PaymentForm f) {
        Invoice inv = invoices.findForUpdate(f.getInvoiceId())
                .filter(i -> i.getStudent().getId().equals(studentId))
                .orElseThrow(() -> new ResourceNotFoundException("Invoice not found"));
        if (inv.getStatus() == InvoiceStatus.PAID) {
            throw new BusinessException("This invoice is already fully paid.");
        }
        BigDecimal amount = f.getAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal limit = payableNow(inv);
        if (amount.compareTo(limit) > 0) {
            throw new BusinessException("The amount is more than what is still due (BDT " + limit + ").");
        }
        String ref = f.getTransactionRef().trim().toUpperCase(Locale.ROOT);
        if (payments.existsByMethodAndTransactionRefIgnoreCase(f.getMethod(), ref)) {
            throw new BusinessException("This transaction reference has already been submitted.");
        }
        Payment p = new Payment();
        p.setInvoice(inv);
        p.setStudent(inv.getStudent());
        p.setAmount(amount);
        p.setMethod(f.getMethod());
        p.setTransactionRef(ref);
        p.setStatus(PaymentStatus.PENDING_VERIFICATION);
        p.setSubmittedAt(LocalDateTime.now(clock));
        Payment saved = payments.save(p);
        audit.record("SUBMIT_PAYMENT", "INVOICE", inv.getId(), f.getMethod() + " " + ref + " BDT " + amount);
        return saved;
    }

    /** Finance staff confirm the money arrived. Safe against double clicks and parallel staff. */
    @Transactional
    public Payment verify(Long paymentId, Long staffId) {
        Payment p = payments.findForUpdate(paymentId).orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        if (p.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            throw new BusinessException("This payment was already " + p.getStatus().name().toLowerCase(Locale.ROOT) + ".");
        }
        Invoice inv = invoices.findForUpdate(p.getInvoice().getId()).orElseThrow();
        BigDecimal remaining = inv.getPayable().subtract(inv.getPaid());
        if (p.getAmount().compareTo(remaining) > 0) {
            throw new BusinessException("The payment (BDT " + p.getAmount() + ") is more than the remaining balance (BDT " + remaining + ").");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        p.setStatus(PaymentStatus.VERIFIED);
        p.setVerifiedBy(staffId);
        p.setVerifiedAt(now);
        p.setReceiptNo("RCPT-" + now.format(DateTimeFormatter.BASIC_ISO_DATE) + "-" + p.getId());
        payments.flush();
        recalculate(inv);
        audit.record("VERIFY_PAYMENT", "INVOICE", inv.getId(), p.getReceiptNo() + " BDT " + p.getAmount());
        notifications.notify(p.getStudent().getId(), "Payment verified: BDT " + p.getAmount(),
                "Receipt " + p.getReceiptNo(), "/student/fees");
        events.publishEvent(new EmailMessage(p.getStudent().getEmail(), "Payment received - " + p.getReceiptNo(), "notification",
                Map.of("name", p.getStudent().getFullName(),
                        "headline", "We have received your payment of BDT " + p.getAmount() + ".",
                        "detail", "Receipt " + p.getReceiptNo() + ", invoice " + inv.getInvoiceNo() + ". Remaining balance: BDT "
                                + inv.getPayable().subtract(inv.getPaid()) + ".",
                        "link", "/student/fees")));
        return p;
    }

    @Transactional
    public Payment reject(Long paymentId, Long staffId, String reason) {
        if (reason == null || reason.trim().length() < 3) {
            throw new BusinessException("Please give a reason for rejecting the payment.");
        }
        Payment p = payments.findForUpdate(paymentId).orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
        if (p.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            throw new BusinessException("This payment was already " + p.getStatus().name().toLowerCase(Locale.ROOT) + ".");
        }
        p.setStatus(PaymentStatus.REJECTED);
        p.setVerifiedBy(staffId);
        p.setVerifiedAt(LocalDateTime.now(clock));
        p.setRejectionReason(reason.trim().length() > 255 ? reason.trim().substring(0, 255) : reason.trim());
        audit.record("REJECT_PAYMENT", "INVOICE", p.getInvoice().getId(), p.getTransactionRef() + ": " + p.getRejectionReason());
        notifications.notify(p.getStudent().getId(), "Payment not verified", p.getRejectionReason(), "/student/fees");
        return p;
    }

    /** Hook for a future online gateway: call ONLY after server-to-server confirmation (see PaymentGateway). */
    @Transactional
    public Payment confirmVerifiedPayment(Long paymentId, Long systemUserId) {
        return verify(paymentId, systemUserId);
    }

    private void recalculate(Invoice inv) {
        BigDecimal paid = payments.sumVerified(inv.getId());
        inv.setPaid(paid);
        inv.setStatus(paid.compareTo(inv.getPayable()) >= 0 ? InvoiceStatus.PAID
                : paid.signum() > 0 ? InvoiceStatus.PARTIAL : InvoiceStatus.UNPAID);
    }

    public Summary summary() {
        return new Summary(payments.totalCollected(), invoices.totalOutstanding(),
                payments.countByStatus(PaymentStatus.PENDING_VERIFICATION));
    }

    /** Daily at 09:00: reminds students whose invoice is due in 3 days or today. */
    @Scheduled(cron = "0 0 9 * * *", zone = "Asia/Dhaka")
    @Transactional
    public void sendPaymentReminders() {
        LocalDate today = LocalDate.now(clock);
        for (Invoice inv : invoices.findByStatusInAndDueDateBetween(EnumSet.of(InvoiceStatus.UNPAID, InvoiceStatus.PARTIAL),
                today, today.plusDays(3))) {
            if (inv.getDueDate().equals(today) || inv.getDueDate().equals(today.plusDays(3))) {
                notifications.notify(inv.getStudent().getId(), "Payment reminder: " + inv.getInvoiceNo(),
                        "BDT " + inv.getPayable().subtract(inv.getPaid()) + " is due on " + inv.getDueDate() + ".", "/student/fees");
            }
        }
    }
}
