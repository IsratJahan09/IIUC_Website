package com.iiuc.ums.shared.audit;

import com.iiuc.ums.shared.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Records important actions (registrations, approvals, deactivations, admin setup...).
 * The actor is taken from the security context; anonymous actions use the given email.
 * Never pass passwords, tokens or OTPs as details.
 */
@Service
public class AuditService {

    public static final String TARGET_USER = "USER";

    private static final int MAX_DETAILS = 500;

    private final AuditLogRepository repository;
    private final Clock clock;

    public AuditService(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Joins the caller's transaction, so the audit row is saved only if the action itself commits. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(String action, String targetType, Long targetId, String details) {
        Long actorId = null;
        String actorEmail = null;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal) {
            actorId = principal.getId();
            actorEmail = principal.getEmail();
        }
        save(actorId, actorEmail, action, targetType, targetId, details);
    }

    /** For actions by someone who is not signed in (registration, first-admin setup). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAnonymous(String actorEmail, String action, String targetType, Long targetId, String details) {
        save(null, actorEmail, action, targetType, targetId, details);
    }

    @Transactional(readOnly = true)
    public List<AuditLog> recent() {
        return repository.findTop10ByOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<AuditLog> latest(int limit) {
        return repository.findAll(org.springframework.data.domain.PageRequest.of(0, limit,
                org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createdAt"))).getContent();
    }

    @Transactional(readOnly = true)
    public List<AuditLog> forTarget(String targetType, Long targetId) {
        return repository.findByTargetTypeAndTargetIdOrderByCreatedAtDesc(targetType, targetId);
    }

    private void save(Long actorId, String actorEmail, String action, String targetType, Long targetId,
                      String details) {
        String safeDetails = details == null ? null
                : details.length() > MAX_DETAILS ? details.substring(0, MAX_DETAILS) : details;
        repository.save(new AuditLog(actorId, actorEmail, action, targetType, targetId, safeDetails,
                currentIp(), LocalDateTime.now(clock)));
    }

    private static String currentIp() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes servletAttrs) {
            HttpServletRequest request = servletAttrs.getRequest();
            return request.getRemoteAddr();
        }
        return null;
    }
}
