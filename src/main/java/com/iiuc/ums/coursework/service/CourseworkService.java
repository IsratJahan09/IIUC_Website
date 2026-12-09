package com.iiuc.ums.coursework.service;

import com.iiuc.ums.communication.service.NotificationService;
import com.iiuc.ums.coursework.dto.AssignmentForm;
import com.iiuc.ums.coursework.dto.MaterialForm;
import com.iiuc.ums.coursework.entity.Assignment;
import com.iiuc.ums.coursework.entity.CourseMaterial;
import com.iiuc.ums.coursework.entity.MaterialKind;
import com.iiuc.ums.coursework.entity.Submission;
import com.iiuc.ums.coursework.repository.AssignmentRepository;
import com.iiuc.ums.coursework.repository.CourseMaterialRepository;
import com.iiuc.ums.coursework.repository.SubmissionRepository;
import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.repository.EnrollmentRepository;
import com.iiuc.ums.enrollment.service.CourseAccess;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.BusinessException;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.storage.FileStorageService;
import com.iiuc.ums.shared.storage.StoredFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * The instructor-to-student connection inside a course: materials, announcements, assignments,
 * submissions and grading. Everything posted reaches only the students enrolled in that section,
 * who also get an in-app notification.
 */
@Service
@Transactional(readOnly = true)
public class CourseworkService {

    private final CourseMaterialRepository materials;
    private final AssignmentRepository assignments;
    private final SubmissionRepository submissions;
    private final EnrollmentRepository enrollments;
    private final CourseAccess access;
    private final FileStorageService storage;
    private final NotificationService notifications;
    private final AuditService audit;
    private final Clock clock;

    public CourseworkService(CourseMaterialRepository materials, AssignmentRepository assignments,
                             SubmissionRepository submissions, EnrollmentRepository enrollments, CourseAccess access,
                             FileStorageService storage, NotificationService notifications, AuditService audit,
                             Clock clock) {
        this.materials = materials;
        this.assignments = assignments;
        this.submissions = submissions;
        this.enrollments = enrollments;
        this.access = access;
        this.storage = storage;
        this.notifications = notifications;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ materials & announcements

    public List<CourseMaterial> materialsOf(Long offeringId) {
        return materials.findByOfferingIdOrderByCreatedAtDesc(offeringId);
    }

    public List<CourseMaterial> recentMaterials(Collection<Long> offeringIds) {
        return offeringIds.isEmpty() ? List.of() : materials.findTop10ByOfferingIdInOrderByCreatedAtDesc(offeringIds);
    }

    public CourseMaterial material(Long id) {
        return materials.findById(id).orElseThrow(() -> new ResourceNotFoundException("Not found"));
    }

    @Transactional
    public CourseMaterial postMaterial(Long instructorId, Long offeringId, MaterialForm f, MultipartFile file) {
        CourseOffering offering = access.requireInstructorOf(offeringId, instructorId);
        CourseMaterial m = new CourseMaterial();
        m.setOffering(offering);
        m.setKind(f.getKind());
        m.setTitle(f.getTitle().trim());
        m.setBody(f.getBody() == null || f.getBody().isBlank() ? null : f.getBody().trim());
        m.setPostedBy(instructorId);
        if (file != null && !file.isEmpty()) {
            StoredFile stored = storage.store(file, FileStorageService.Category.DOCUMENT);
            m.setFilePath(stored.path());
            m.setFileName(stored.originalName());
            m.setContentType(stored.contentType());
        } else if (f.getKind() == MaterialKind.MATERIAL && m.getBody() == null) {
            throw new BusinessException("Add a file or some text to the material.");
        }
        CourseMaterial saved = materials.save(m);
        String label = f.getKind() == MaterialKind.ANNOUNCEMENT ? "Announcement" : "New material";
        notifications.notifyAll(enrollments.findActiveStudentIds(offeringId),
                label + " in " + offering.getCourse().getCode() + ": " + saved.getTitle(), null,
                "/student/courses/" + offeringId);
        audit.record("POST_" + f.getKind().name(), "OFFERING", offeringId, saved.getTitle());
        return saved;
    }

    @Transactional
    public void deleteMaterial(Long instructorId, Long materialId) {
        CourseMaterial m = material(materialId);
        access.requireInstructorOf(m.getOffering().getId(), instructorId);
        materials.delete(m);
        storage.delete(m.getFilePath());
        audit.record("DELETE_MATERIAL", "OFFERING", m.getOffering().getId(), m.getTitle());
    }

    // ------------------------------------------------------------------ assignments

    public List<Assignment> assignmentsOf(Long offeringId) {
        return assignments.findByOfferingIdOrderByDueAtDesc(offeringId);
    }

    public List<Assignment> assignmentsFor(Collection<Long> offeringIds) {
        return offeringIds.isEmpty() ? List.of() : assignments.findByOfferingIdInOrderByDueAtAsc(offeringIds);
    }

    public Assignment assignment(Long id) {
        return assignments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Assignment not found"));
    }

    @Transactional
    public Assignment saveAssignment(Long instructorId, Long offeringId, Long assignmentId, AssignmentForm f,
                                     MultipartFile file) {
        CourseOffering offering = access.requireInstructorOf(offeringId, instructorId);
        Assignment a;
        if (assignmentId == null) {
            if (f.getDueAt().isBefore(LocalDateTime.now(clock))) {
                throw new BusinessException("The deadline must be in the future.");
            }
            a = new Assignment();
            a.setOffering(offering);
            a.setCreatedBy(instructorId);
        } else {
            a = assignment(assignmentId);
            if (!a.getOffering().getId().equals(offeringId)) {
                throw new ResourceNotFoundException("Assignment not found");
            }
        }
        a.setTitle(f.getTitle().trim());
        a.setDescription(f.getDescription() == null || f.getDescription().isBlank() ? null : f.getDescription().trim());
        a.setDueAt(f.getDueAt());
        a.setMaxMarks(f.getMaxMarks());
        a.setAllowLate(f.isAllowLate());
        a.setAllowResubmission(f.isAllowResubmission());
        if (file != null && !file.isEmpty()) {
            StoredFile stored = storage.store(file, FileStorageService.Category.DOCUMENT);
            storage.delete(a.getFilePath());
            a.setFilePath(stored.path());
            a.setFileName(stored.originalName());
            a.setContentType(stored.contentType());
        }
        Assignment saved = assignments.save(a);
        if (assignmentId == null) {
            notifications.notifyAll(enrollments.findActiveStudentIds(offeringId),
                    "New assignment in " + offering.getCourse().getCode() + ": " + saved.getTitle(),
                    "Due " + saved.getDueAt().toString().replace('T', ' '), "/student/assignments/" + saved.getId());
        }
        audit.record(assignmentId == null ? "CREATE_ASSIGNMENT" : "UPDATE_ASSIGNMENT", "OFFERING", offeringId, saved.getTitle());
        return saved;
    }

    // ------------------------------------------------------------------ submissions

    public Optional<Submission> submissionOf(Long assignmentId, Long studentId) {
        return submissions.findByAssignmentIdAndStudentId(assignmentId, studentId);
    }

    public List<Submission> submissionsOf(Long assignmentId) {
        return submissions.findByAssignmentIdOrderByStudentStudentIdAsc(assignmentId);
    }

    public List<Submission> submissionsByStudent(Long studentId) {
        return submissions.findByStudentId(studentId);
    }

    public Submission submission(Long id) {
        return submissions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Submission not found"));
    }

    /** Only enrolled students; deadline and resubmission rules enforced here, never in the page. */
    @Transactional
    public Submission submit(Long studentId, Long assignmentId, MultipartFile file, String note) {
        Assignment a = assignment(assignmentId);
        Enrollment enrollment = access.requireEnrolled(a.getOffering().getId(), studentId);
        LocalDateTime now = LocalDateTime.now(clock);
        boolean late = now.isAfter(a.getDueAt());
        if (late && !a.isAllowLate()) {
            throw new BusinessException("The deadline has passed and late submissions are not accepted.");
        }
        Optional<Submission> existing = submissions.findByAssignmentIdAndStudentId(assignmentId, studentId);
        if (existing.isPresent()) {
            if (!a.isAllowResubmission()) {
                throw new BusinessException("You have already submitted and resubmission is not allowed.");
            }
            if (existing.get().getMarks() != null) {
                throw new BusinessException("This submission has already been graded and cannot be replaced.");
            }
        }
        StoredFile stored = storage.store(file, FileStorageService.Category.DOCUMENT);
        Submission s = existing.orElseGet(Submission::new);
        String oldFile = s.getFilePath();
        s.setAssignment(a);
        s.setStudent(enrollment.getStudent());
        s.setFilePath(stored.path());
        s.setFileName(stored.originalName());
        s.setContentType(stored.contentType());
        s.setNote(note == null || note.isBlank() ? null : note.trim().substring(0, Math.min(note.trim().length(), 1000)));
        s.setSubmittedAt(now);
        s.setLate(late);
        s.setAttempt(existing.isPresent() ? s.getAttempt() + 1 : 1);
        Submission saved = submissions.save(s);
        storage.delete(oldFile);
        audit.record(existing.isPresent() ? "RESUBMIT_ASSIGNMENT" : "SUBMIT_ASSIGNMENT", "ASSIGNMENT", assignmentId,
                enrollment.getStudent().getStudentId() + (late ? " (late)" : ""));
        return saved;
    }

    /** Only the course's instructor can grade; marks must be between 0 and the assignment maximum. */
    @Transactional
    public void grade(Long instructorId, Long submissionId, BigDecimal marks, String feedback) {
        Submission s = submission(submissionId);
        access.requireInstructorOf(s.getAssignment().getOffering().getId(), instructorId);
        if (marks == null || marks.signum() < 0 || marks.compareTo(s.getAssignment().getMaxMarks()) > 0) {
            throw new BusinessException("Marks must be between 0 and " + s.getAssignment().getMaxMarks().stripTrailingZeros().toPlainString() + ".");
        }
        s.setMarks(marks);
        s.setFeedback(feedback == null || feedback.isBlank() ? null : feedback.trim());
        s.setGradedAt(LocalDateTime.now(clock));
        s.setGradedBy(instructorId);
        notifications.notify(s.getStudent().getId(), "Assignment graded: " + s.getAssignment().getTitle(),
                "You received " + marks.stripTrailingZeros().toPlainString() + " / "
                        + s.getAssignment().getMaxMarks().stripTrailingZeros().toPlainString(),
                "/student/assignments/" + s.getAssignment().getId());
        audit.record("GRADE_SUBMISSION", "ASSIGNMENT", s.getAssignment().getId(), s.getStudent().getStudentId() + " = " + marks);
    }
}
