package com.iiuc.ums.identity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Instructor or staff registration: the student fields plus employee details.
 * These accounts always wait for administrator approval.
 */
public class StaffRegistrationForm extends StudentRegistrationForm {

    @NotBlank(message = "Employee ID is required")
    @Pattern(regexp = "^[A-Za-z0-9/-]{3,30}$",
            message = "Employee ID must be 3-30 letters, digits, '-' or '/'")
    private String employeeId;

    @NotBlank(message = "Designation is required")
    @Size(max = 80, message = "Designation is too long")
    private String designation;

    public String getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(String employeeId) {
        this.employeeId = employeeId;
    }

    public String getDesignation() {
        return designation;
    }

    public void setDesignation(String designation) {
        this.designation = designation;
    }
}
