package com.iiuc.ums.shared.web;

import com.iiuc.ums.coursework.entity.Assignment;
import com.iiuc.ums.coursework.entity.CourseMaterial;
import com.iiuc.ums.coursework.entity.Submission;
import com.iiuc.ums.coursework.service.CourseworkService;
import com.iiuc.ums.enrollment.service.CourseAccess;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.service.UserAccountService;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import com.iiuc.ums.shared.security.UserPrincipal;
import com.iiuc.ums.shared.storage.FileStorageService;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.concurrent.TimeUnit;

/**
 * Serves uploaded files only after an ownership check. Files are never in the static web root,
 * so knowing a file name is not enough to download it. Unauthorised requests get 404.
 */
@Controller
@RequestMapping("/files")
public class FileController {

    private final FileStorageService storage;
    private final CourseworkService coursework;
    private final CourseAccess access;
    private final UserAccountService accounts;

    public FileController(FileStorageService storage, CourseworkService coursework, CourseAccess access,
                          UserAccountService accounts) {
        this.storage = storage;
        this.coursework = coursework;
        this.access = access;
        this.accounts = accounts;
    }

    @GetMapping("/materials/{id}")
    public ResponseEntity<Resource> material(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id) {
        CourseMaterial m = coursework.material(id);
        if (m.getFilePath() == null || !access.canView(m.getOffering(), me)) {
            throw new ResourceNotFoundException("File not found");
        }
        return Downloads.attachment(storage.load(m.getFilePath()), m.getFileName(), m.getContentType());
    }

    @GetMapping("/assignments/{id}")
    public ResponseEntity<Resource> assignment(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id) {
        Assignment a = coursework.assignment(id);
        if (a.getFilePath() == null || !access.canView(a.getOffering(), me)) {
            throw new ResourceNotFoundException("File not found");
        }
        return Downloads.attachment(storage.load(a.getFilePath()), a.getFileName(), a.getContentType());
    }

    /** A submission: only its student, the section's instructor or an admin. */
    @GetMapping("/submissions/{id}")
    public ResponseEntity<Resource> submission(@AuthenticationPrincipal UserPrincipal me, @PathVariable Long id) {
        Submission s = coursework.submission(id);
        boolean owner = s.getStudent().getId().equals(me.getId());
        boolean teacher = me.getRole() != Role.STUDENT && access.canView(s.getAssignment().getOffering(), me);
        if (s.getFilePath() == null || !(owner || teacher)) {
            throw new ResourceNotFoundException("File not found");
        }
        return Downloads.attachment(storage.load(s.getFilePath()), s.getFileName(), s.getContentType());
    }

    /** Profile photos: visible to signed-in users only (directory, class lists). */
    @GetMapping("/photos/{userId}")
    public ResponseEntity<Resource> photo(@PathVariable Long userId) {
        User user = accounts.entity(userId);
        if (user.getPhotoPath() == null) {
            throw new ResourceNotFoundException("Photo not found");
        }
        MediaType type = user.getPhotoPath().toLowerCase().endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePrivate())
                .header("X-Content-Type-Options", "nosniff")
                .body(storage.load(user.getPhotoPath()));
    }
}
