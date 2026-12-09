package com.iiuc.ums.identity.dto;

import com.iiuc.ums.shared.validation.FieldsMatch;
import com.iiuc.ums.shared.validation.ValidationPatterns;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Student self-registration. The role is fixed by the URL (/register/student) and
 * is never read from the request, so nobody can register as ADMIN.
 */
@FieldsMatch(first = "password", second = "confirmPassword", message = "Passwords do not match")
public class StudentRegistrationForm {

    @NotBlank(message = "Full name is required")
    @Size(min = 3, max = 120, message = "Full name must be between 3 and 120 characters")
    private String fullName;

    @NotBlank(message = "Email is required")
    @Email(message = "Enter a valid email address")
    @Size(max = 190, message = "Email is too long")
    private String email;

    @Pattern(regexp = ValidationPatterns.OPTIONAL_BD_PHONE,
            message = "Enter a valid Bangladeshi mobile number, e.g. 01712345678")
    private String phone;

    @NotBlank(message = "Password is required")
    @Pattern(regexp = ValidationPatterns.STRONG_PASSWORD, message = ValidationPatterns.STRONG_PASSWORD_MESSAGE)
    private String password;

    @NotBlank(message = "Please confirm your password")
    private String confirmPassword;

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getConfirmPassword() {
        return confirmPassword;
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = confirmPassword;
    }

    /** Never send typed passwords back to the browser. */
    public void clearPasswords() {
        this.password = null;
        this.confirmPassword = null;
    }
}
