package com.iiuc.ums.reports.service;

import com.iiuc.ums.academics.entity.Semester;
import com.iiuc.ums.academics.service.AcademicService;
import com.iiuc.ums.attendance.service.AttendanceService;
import com.iiuc.ums.coursework.entity.Assignment;
import com.iiuc.ums.coursework.service.CourseworkService;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.service.OfferingService;
import com.iiuc.ums.finance.entity.Invoice;
import com.iiuc.ums.finance.service.FinanceService;
import com.iiuc.ums.people.repository.StudentProfileRepository;
import com.iiuc.ums.results.entity.Result;
import com.iiuc.ums.results.entity.ResultStatus;
import com.iiuc.ums.results.repository.ResultRepository;
import com.iiuc.ums.shared.exception.BusinessException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds tabular reports and exports them to Excel (.xlsx). The same data is shown as a printable
 * page, which the browser can save as PDF ("Print -> Save as PDF").
 */
@Service
@Transactional(readOnly = true)
public class ReportService {

    /** A report: title, column headers and rows of text. */
    public record Report(String title, List<String> headers, List<List<String>> rows) {
    }

    /** Report types for authorised office users (admin, staff). */
    public static final Map<String, String> TYPES = new LinkedHashMap<>();

    static {
        TYPES.put("enrollment", "Student enrollment by course");
        TYPES.put("departments", "Department-wise students");
        TYPES.put("results", "Semester results");
        TYPES.put("attendance", "Course-wise attendance");
        TYPES.put("instructors", "Instructor courses");
        TYPES.put("finance", "Financial report (invoices)");
        TYPES.put("outstanding", "Outstanding payments");
        TYPES.put("assignments", "Assignment submissions");
    }

    private final AcademicService academics;
    private final OfferingService offerings;
    private final AttendanceService attendance;
    private final CourseworkService coursework;
    private final FinanceService finance;
    private final ResultRepository results;
    private final StudentProfileRepository profiles;

    public ReportService(AcademicService academics, OfferingService offerings, AttendanceService attendance,
                         CourseworkService coursework, FinanceService finance, ResultRepository results,
                         StudentProfileRepository profiles) {
        this.academics = academics;
        this.offerings = offerings;
        this.attendance = attendance;
        this.coursework = coursework;
        this.finance = finance;
        this.results = results;
        this.profiles = profiles;
    }

    public Report build(String type, Long semesterId, Long offeringId) {
        Semester semester = semesterId == null ? null : academics.semester(semesterId);
        String sem = semester == null ? "" : " - " + semester.getName();
        return switch (type) {
            case "enrollment" -> {
                List<List<String>> rows = new ArrayList<>();
                for (CourseOffering o : offerings.bySemester(requireSemester(semester).getId())) {
                    rows.add(List.of(o.getCourse().getCode(), o.getCourse().getTitle(), o.getSection(),
                            o.getInstructor() == null ? "-" : o.getInstructor().getFullName(),
                            String.valueOf(offerings.enrolledCount(o.getId())), String.valueOf(o.getCapacity())));
                }
                yield new Report(TYPES.get(type) + sem, List.of("Course", "Title", "Section", "Instructor", "Enrolled", "Capacity"), rows);
            }
            case "departments" -> {
                List<List<String>> rows = new ArrayList<>();
                for (Object[] r : profiles.countActiveStudentsByDepartment()) {
                    rows.add(List.of(String.valueOf(r[0]), String.valueOf(r[1]), String.valueOf(r[2])));
                }
                yield new Report(TYPES.get(type), List.of("Code", "Department", "Active students"), rows);
            }
            case "results" -> {
                List<List<String>> rows = new ArrayList<>();
                for (Result r : results.findByEnrollmentOfferingSemesterIdAndStatus(requireSemester(semester).getId(), ResultStatus.PUBLISHED)) {
                    rows.add(List.of(r.getEnrollment().getStudent().getStudentId(), r.getEnrollment().getStudent().getFullName(),
                            r.getEnrollment().getOffering().getCourse().getCode(), num(r.getTotal()), r.getLetter(), num(r.getGradePoint())));
                }
                rows.sort((a, b) -> (a.get(0) + a.get(2)).compareTo(b.get(0) + b.get(2)));
                yield new Report(TYPES.get(type) + sem, List.of("Student ID", "Name", "Course", "Total", "Grade", "Grade point"), rows);
            }
            case "attendance" -> {
                if (offeringId == null) {
                    throw new BusinessException("Choose a course for the attendance report.");
                }
                yield attendanceReport(offerings.offering(offeringId));
            }
            case "instructors" -> {
                List<List<String>> rows = new ArrayList<>();
                for (CourseOffering o : offerings.bySemester(requireSemester(semester).getId())) {
                    rows.add(List.of(o.getInstructor() == null ? "(unassigned)" : o.getInstructor().getFullName(),
                            o.getCourse().getCode() + " (" + o.getSection() + ")", o.getCourse().getTitle(),
                            num(o.getCourse().getCredits()), String.valueOf(offerings.enrolledCount(o.getId()))));
                }
                rows.sort((a, b) -> a.get(0).compareTo(b.get(0)));
                yield new Report(TYPES.get(type) + sem, List.of("Instructor", "Course", "Title", "Credits", "Students"), rows);
            }
            case "finance" -> {
                List<List<String>> rows = new ArrayList<>();
                BigDecimal payable = BigDecimal.ZERO;
                BigDecimal paid = BigDecimal.ZERO;
                for (Invoice i : finance.invoicesForSemester(requireSemester(semester).getId())) {
                    rows.add(List.of(i.getInvoiceNo(), i.getStudent().getStudentId(), i.getStudent().getFullName(),
                            num(i.getGross()), num(i.getDiscount()), num(i.getPayable()), num(i.getPaid()),
                            num(i.getPayable().subtract(i.getPaid())), i.getStatus().name()));
                    payable = payable.add(i.getPayable());
                    paid = paid.add(i.getPaid());
                }
                rows.add(List.of("TOTAL", "", "", "", "", num(payable), num(paid), num(payable.subtract(paid)), ""));
                yield new Report(TYPES.get(type) + sem, List.of("Invoice", "Student ID", "Name", "Gross", "Waiver", "Payable",
                        "Paid", "Due", "Status"), rows);
            }
            case "outstanding" -> {
                List<List<String>> rows = new ArrayList<>();
                for (Invoice i : finance.outstandingInvoices()) {
                    rows.add(List.of(i.getInvoiceNo(), i.getStudent().getStudentId(), i.getStudent().getFullName(),
                            i.getSemester().getName(), num(i.getPayable().subtract(i.getPaid())), String.valueOf(i.getDueDate())));
                }
                yield new Report(TYPES.get(type), List.of("Invoice", "Student ID", "Name", "Semester", "Due (BDT)", "Due date"), rows);
            }
            case "assignments" -> {
                List<List<String>> rows = new ArrayList<>();
                for (CourseOffering o : offerings.bySemester(requireSemester(semester).getId())) {
                    long students = offerings.enrolledCount(o.getId());
                    for (Assignment a : coursework.assignmentsOf(o.getId())) {
                        long submitted = coursework.submissionsOf(a.getId()).size();
                        rows.add(List.of(o.getCourse().getCode() + " (" + o.getSection() + ")", a.getTitle(),
                                String.valueOf(a.getDueAt()).replace('T', ' '), String.valueOf(submitted), String.valueOf(students)));
                    }
                }
                yield new Report(TYPES.get(type) + sem, List.of("Course", "Assignment", "Deadline", "Submitted", "Students"), rows);
            }
            default -> throw new BusinessException("Unknown report.");
        };
    }

    public Report attendanceReport(CourseOffering o) {
        List<List<String>> rows = new ArrayList<>();
        for (AttendanceService.Summary s : attendance.courseReport(o.getId())) {
            rows.add(List.of(s.enrollment().getStudent().getStudentId(), s.enrollment().getStudent().getFullName(),
                    String.valueOf(s.classes()), String.valueOf(s.present()), String.valueOf(s.late()),
                    String.valueOf(s.absent()), s.percent() + "%"));
        }
        return new Report("Attendance - " + o.getCourse().getCode() + " (" + o.getSection() + ") - " + o.getSemester().getName(),
                List.of("Student ID", "Name", "Classes", "Present", "Late", "Absent", "Attendance"), rows);
    }

    /** Writes the report as an .xlsx workbook with a bold header row. */
    public byte[] toExcel(Report report) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Report");
            CellStyle bold = wb.createCellStyle();
            Font font = wb.createFont();
            font.setBold(true);
            bold.setFont(font);
            Row title = sheet.createRow(0);
            Cell titleCell = title.createCell(0);
            titleCell.setCellValue(report.title());
            titleCell.setCellStyle(bold);
            Row header = sheet.createRow(2);
            for (int c = 0; c < report.headers().size(); c++) {
                Cell cell = header.createCell(c);
                cell.setCellValue(report.headers().get(c));
                cell.setCellStyle(bold);
            }
            int r = 3;
            for (List<String> row : report.rows()) {
                Row x = sheet.createRow(r++);
                for (int c = 0; c < row.size(); c++) {
                    String v = row.get(c);
                    // Protect against spreadsheet formula injection ("=", "+", "-", "@" at the start).
                    if (v != null && !v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0 && !v.matches("-?\\d+(\\.\\d+)?")) {
                        v = "'" + v;
                    }
                    x.createCell(c).setCellValue(v);
                }
            }
            for (int c = 0; c < report.headers().size(); c++) {
                sheet.autoSizeColumn(c);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new BusinessException("The Excel file could not be created.");
        }
    }

    private static Semester requireSemester(Semester s) {
        if (s == null) {
            throw new BusinessException("Choose a semester.");
        }
        return s;
    }

    private static String num(BigDecimal v) {
        return v == null ? "-" : v.stripTrailingZeros().toPlainString();
    }
}
