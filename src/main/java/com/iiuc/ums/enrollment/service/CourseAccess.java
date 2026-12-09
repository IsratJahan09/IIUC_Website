package com.iiuc.ums.enrollment.service;

import com.iiuc.ums.enrollment.entity.CourseOffering;
import com.iiuc.ums.enrollment.entity.Enrollment;
import com.iiuc.ums.enrollment.entity.EnrollmentStatus;
import com.iiuc.ums.enrollment.repository.CourseOfferingRepository;
import com.iiuc.ums.enrollment.repository.EnrollmentRepository;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.security.UserPrincipal;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Record-level access rules shared by attendance, coursework and results.
 * A request for someone else's course gets "not found" (404), so ids cannot be probed.
 */
@Component
@Transactional(readOnly = true)
public class CourseAccess {

    private final CourseOfferingRepository offerings;
    private final EnrollmentRepository enrollments;

    public CourseAccess(CourseOfferingRepository offerings, EnrollmentRepository enrollments) {
        this.offerings = offerings;
        this.enrollments = enrollments;
    }

    /** The offering, if the user is its assigned instructor. */
    public CourseOffering requireInstructorOf(Long offeringId, Long instructorId) {
        return offerings.findById(offeringId)
                .filter(o -> o.getInstructor() != null && o.getInstructor().getId().equals(instructorId))
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));
    }

    /** The student's active enrollment in the offering. */
    public Enrollment requireEnrolled(Long offeringId, Long studentId) {
        return enrollments.findByStudentIdAndOfferingId(studentId, offeringId)
                .filter(e -> e.getStatus() == EnrollmentStatus.ENROLLED)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found"));
    }

    /** Admin, the assigned instructor, or an enrolled student may see a course's materials. */
    public boolean canView(CourseOffering offering, UserPrincipal user) {
        if (user.getRole() == Role.ADMIN) {
            return true;
        }
        if (user.getRole() == Role.INSTRUCTOR) {
            return offering.getInstructor() != null && offering.getInstructor().getId().equals(user.getId());
        }
        if (user.getRole() == Role.STUDENT) {
            return enrollments.existsByStudentIdAndOfferingIdAndStatus(user.getId(), offering.getId(), EnrollmentStatus.ENROLLED);
        }
        return false;
    }
}
