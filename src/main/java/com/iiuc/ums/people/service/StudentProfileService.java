package com.iiuc.ums.people.service;

import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.people.dto.ProfileForm;
import com.iiuc.ums.people.entity.StudentProfile;
import com.iiuc.ums.people.repository.StudentProfileRepository;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.storage.FileStorageService;
import com.iiuc.ums.shared.storage.StoredFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Student profile. Students may change only personal fields and their photo;
 * student ID, program, CGPA, grades and fees are never editable here.
 */
@Service
@Transactional(readOnly = true)
public class StudentProfileService {

    private final StudentProfileRepository profiles;
    private final UserRepository users;
    private final FileStorageService storage;
    private final AuditService audit;

    public StudentProfileService(StudentProfileRepository profiles, UserRepository users, FileStorageService storage,
                                 AuditService audit) {
        this.profiles = profiles;
        this.users = users;
        this.storage = storage;
        this.audit = audit;
    }

    /** Returns the student's profile, creating an empty one the first time. */
    @Transactional
    public StudentProfile profileOf(Long userId) {
        return profiles.findByUserId(userId).orElseGet(() -> {
            User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
            if (user.getRole() != Role.STUDENT) {
                throw new ResourceNotFoundException("Not a student");
            }
            StudentProfile p = new StudentProfile();
            p.setUser(user);
            return profiles.save(p);
        });
    }

    public ProfileForm formFor(StudentProfile p) {
        ProfileForm f = new ProfileForm();
        f.setPhone(p.getUser().getPhone());
        f.setDateOfBirth(p.getDateOfBirth());
        f.setGender(p.getGender());
        f.setAddress(p.getAddress());
        f.setGuardianName(p.getGuardianName());
        f.setGuardianRelation(p.getGuardianRelation());
        f.setGuardianPhone(p.getGuardianPhone());
        return f;
    }

    /** Only the permitted personal fields are copied: nothing else can be changed through this form. */
    @Transactional
    public void updateOwnProfile(Long userId, ProfileForm f) {
        StudentProfile p = profileOf(userId);
        p.getUser().setPhone(blankToNull(f.getPhone()));
        p.setDateOfBirth(f.getDateOfBirth());
        p.setGender(blankToNull(f.getGender()));
        p.setAddress(blankToNull(f.getAddress()));
        p.setGuardianName(blankToNull(f.getGuardianName()));
        p.setGuardianRelation(blankToNull(f.getGuardianRelation()));
        p.setGuardianPhone(blankToNull(f.getGuardianPhone()));
        audit.record("UPDATE_OWN_PROFILE", AuditService.TARGET_USER, userId, null);
    }

    /** Any signed-in user may change their own photo (JPEG/PNG, max 2 MB, content checked). */
    @Transactional
    public void updatePhoto(Long userId, MultipartFile file) {
        User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User not found"));
        StoredFile stored = storage.store(file, FileStorageService.Category.PHOTO);
        String old = user.getPhotoPath();
        user.setPhotoPath(stored.path());
        storage.delete(old);
        audit.record("UPDATE_PHOTO", AuditService.TARGET_USER, userId, null);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
