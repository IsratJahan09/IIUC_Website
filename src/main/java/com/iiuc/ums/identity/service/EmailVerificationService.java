package com.iiuc.ums.identity.service;

import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.entity.VerificationToken;
import com.iiuc.ums.identity.entity.VerificationToken.Purpose;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.identity.repository.VerificationTokenRepository;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.config.AppProperties;
import com.iiuc.ums.shared.mail.EmailMessage;
import com.iiuc.ums.shared.security.RateLimiter;
import com.iiuc.ums.shared.security.TokenHasher;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * Email verification after registration: a one-time link valid for 24 hours.
 * Resending is rate-limited and always answered with the same generic message.
 */
@Service
public class EmailVerificationService {

    static final int LINK_VALID_HOURS = 24;
    static final int RESEND_COOLDOWN_SECONDS = 60;
    static final int MAX_LINKS_PER_HOUR = 5;

    private final UserRepository userRepository;
    private final VerificationTokenRepository tokenRepository;
    private final TokenHasher hasher;
    private final RateLimiter rateLimiter;
    private final ApplicationEventPublisher events;
    private final AuditService auditService;
    private final AppProperties properties;
    private final Clock clock;

    public EmailVerificationService(UserRepository userRepository, VerificationTokenRepository tokenRepository,
                                    TokenHasher hasher, RateLimiter rateLimiter, ApplicationEventPublisher events,
                                    AuditService auditService, AppProperties properties, Clock clock) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.hasher = hasher;
        this.rateLimiter = rateLimiter;
        this.events = events;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
    }

    /** Creates a new verification link for the user and emails it (after the transaction commits). */
    @Transactional
    public void sendVerification(User user) {
        LocalDateTime now = LocalDateTime.now(clock);
        tokenRepository.invalidateAll(user.getId(), Purpose.EMAIL_VERIFY, now);
        String token = hasher.randomToken();
        tokenRepository.save(new VerificationToken(user.getId(), Purpose.EMAIL_VERIFY, hasher.hash(token), now,
                now.plusHours(LINK_VALID_HOURS)));
        events.publishEvent(new EmailMessage(user.getEmail(), "Verify your email address", "verify-email",
                Map.of("name", user.getFullName(),
                        "link", properties.baseUrl() + "/verify-email?token=" + token,
                        "hours", LINK_VALID_HOURS)));
    }

    /** Returns true when the token was valid; the account's email is then marked verified. */
    @Transactional
    public boolean verify(String token) {
        if (token == null || token.isBlank() || token.length() > 100) {
            return false;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<VerificationToken> found = tokenRepository.findByTokenHashAndPurpose(hasher.hash(token),
                Purpose.EMAIL_VERIFY);
        if (found.isEmpty() || !found.get().isUsable(now, Integer.MAX_VALUE)) {
            return false;
        }
        VerificationToken vt = found.get();
        vt.markUsed(now);
        userRepository.findById(vt.getUserId()).ifPresent(user -> {
            user.setEmailVerified(true);
            auditService.recordAnonymous(user.getEmail(), "VERIFY_EMAIL", AuditService.TARGET_USER, user.getId(), null);
        });
        return true;
    }

    /** Sends a new link if allowed. Never reveals whether the email exists. */
    @Transactional
    public void resend(String rawEmail, String clientIp) {
        if (!rateLimiter.tryAcquire("verify-ip:" + clientIp, 10, Duration.ofHours(1))) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        userRepository.findByEmail(EmailNormalizer.normalize(rawEmail))
                .filter(user -> !user.isEmailVerified())
                .filter(user -> allowedToSend(user.getId(), now))
                .ifPresent(this::sendVerification);
    }

    private boolean allowedToSend(Long userId, LocalDateTime now) {
        Optional<VerificationToken> last = tokenRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(userId,
                Purpose.EMAIL_VERIFY);
        if (last.isPresent() && last.get().getCreatedAt().isAfter(now.minusSeconds(RESEND_COOLDOWN_SECONDS))) {
            return false;
        }
        return tokenRepository.countByUserIdAndPurposeAndCreatedAtAfter(userId, Purpose.EMAIL_VERIFY,
                now.minusHours(1)) < MAX_LINKS_PER_HOUR;
    }
}
