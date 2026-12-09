package com.iiuc.ums.identity.service;

import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.entity.VerificationToken;
import com.iiuc.ums.identity.entity.VerificationToken.Purpose;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.identity.repository.VerificationTokenRepository;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.mail.EmailMessage;
import com.iiuc.ums.shared.security.OtpGenerator;
import com.iiuc.ums.shared.security.RateLimiter;
import com.iiuc.ums.shared.security.SessionInvalidator;
import com.iiuc.ums.shared.security.TokenHasher;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

/**
 * Forgot-password with a six-digit email OTP.
 * <ul>
 *   <li>OTP from SecureRandom, stored only as an HMAC hash, valid 5 minutes, single use.</li>
 *   <li>5 wrong tries kill the code. A new code invalidates older ones.</li>
 *   <li>Requests: 60 s cooldown and 5 per hour per account, 10 per hour per IP address.</li>
 *   <li>Every response is generic: the page never reveals whether an email is registered.</li>
 *   <li>The password can only be changed with a reset ticket issued after a correct OTP.</li>
 * </ul>
 * The OTP never appears in logs, pages or exceptions.
 */
@Service
public class PasswordResetService {

    public static final int OTP_VALID_MINUTES = 5;
    public static final int MAX_WRONG_ATTEMPTS = 5;
    public static final int RESEND_COOLDOWN_SECONDS = 60;
    static final int MAX_CODES_PER_HOUR = 5;
    static final int MAX_REQUESTS_PER_IP_HOUR = 10;

    public enum Outcome { VALID, WRONG_CODE, EXPIRED_OR_USED }

    /** Result of checking a code. {@code userId} is set only when VALID. */
    public record CheckResult(Outcome outcome, Long userId, int attemptsLeft) {
    }

    private final UserRepository userRepository;
    private final VerificationTokenRepository tokenRepository;
    private final TokenHasher hasher;
    private final OtpGenerator otpGenerator;
    private final RateLimiter rateLimiter;
    private final PasswordEncoder passwordEncoder;
    private final SessionInvalidator sessionInvalidator;
    private final ApplicationEventPublisher events;
    private final AuditService auditService;
    private final Clock clock;

    public PasswordResetService(UserRepository userRepository, VerificationTokenRepository tokenRepository,
                                TokenHasher hasher, OtpGenerator otpGenerator, RateLimiter rateLimiter,
                                PasswordEncoder passwordEncoder, SessionInvalidator sessionInvalidator,
                                ApplicationEventPublisher events, AuditService auditService, Clock clock) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.hasher = hasher;
        this.otpGenerator = otpGenerator;
        this.rateLimiter = rateLimiter;
        this.passwordEncoder = passwordEncoder;
        this.sessionInvalidator = sessionInvalidator;
        this.events = events;
        this.auditService = auditService;
        this.clock = clock;
    }

    /** Sends a code if the email belongs to an account and limits allow it. Silent otherwise. */
    @Transactional
    public void requestCode(String rawEmail, String clientIp) {
        if (!rateLimiter.tryAcquire("otp-ip:" + clientIp, MAX_REQUESTS_PER_IP_HOUR, Duration.ofHours(1))) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<User> found = userRepository.findByEmail(EmailNormalizer.normalize(rawEmail));
        if (found.isEmpty() || !allowedToSend(found.get().getId(), now)) {
            return;
        }
        User user = found.get();
        tokenRepository.invalidateAll(user.getId(), Purpose.PASSWORD_RESET, now);
        String code = otpGenerator.sixDigits();
        tokenRepository.save(new VerificationToken(user.getId(), Purpose.PASSWORD_RESET, hasher.hash(code), now,
                now.plusMinutes(OTP_VALID_MINUTES)));
        auditService.recordAnonymous(user.getEmail(), "PASSWORD_RESET_REQUESTED", AuditService.TARGET_USER,
                user.getId(), null);
        events.publishEvent(new EmailMessage(user.getEmail(), "Your password reset code", "password-otp",
                Map.of("name", user.getFullName(), "code", code, "minutes", OTP_VALID_MINUTES)));
    }

    /**
     * Checks a code. A wrong code is counted (the count is saved even though the check fails).
     * Never throws for a wrong code, so the attempt counter is always committed.
     */
    @Transactional
    public CheckResult checkCode(String rawEmail, String code) {
        LocalDateTime now = LocalDateTime.now(clock);
        Optional<User> user = userRepository.findByEmail(EmailNormalizer.normalize(rawEmail));
        if (user.isEmpty() || code == null || !code.matches("\\d{6}")) {
            return new CheckResult(Outcome.WRONG_CODE, null, 0);
        }
        Optional<VerificationToken> latest = tokenRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(
                user.get().getId(), Purpose.PASSWORD_RESET);
        if (latest.isEmpty() || !latest.get().isUsable(now, MAX_WRONG_ATTEMPTS)) {
            return new CheckResult(Outcome.EXPIRED_OR_USED, null, 0);
        }
        VerificationToken token = latest.get();
        if (!hasher.matches(code, token.getTokenHash())) {
            int left = token.registerWrongAttempt(MAX_WRONG_ATTEMPTS);
            return new CheckResult(left == 0 ? Outcome.EXPIRED_OR_USED : Outcome.WRONG_CODE, null, left);
        }
        token.markUsed(now); // single use: the same code can never be used again
        return new CheckResult(Outcome.VALID, user.get().getId(), MAX_WRONG_ATTEMPTS);
    }

    /** Sets the new password. Only call with a user id from a VALID check (reset ticket). */
    @Transactional
    public void resetPassword(Long userId, String newPassword) {
        LocalDateTime now = LocalDateTime.now(clock);
        User user = userRepository.findById(userId).orElseThrow();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.clearLoginFailures();
        user.setEmailVerified(true); // receiving the OTP proves the person controls this mailbox
        tokenRepository.invalidateAll(userId, Purpose.PASSWORD_RESET, now);
        sessionInvalidator.signOutEverywhere(userId, user.getEmail());
        auditService.recordAnonymous(user.getEmail(), "PASSWORD_RESET_COMPLETED", AuditService.TARGET_USER, userId, null);
        events.publishEvent(new EmailMessage(user.getEmail(), "Your password was changed", "password-changed",
                Map.of("name", user.getFullName())));
    }

    private boolean allowedToSend(Long userId, LocalDateTime now) {
        Optional<VerificationToken> last = tokenRepository.findTopByUserIdAndPurposeOrderByCreatedAtDesc(userId,
                Purpose.PASSWORD_RESET);
        if (last.isPresent() && last.get().getCreatedAt().isAfter(now.minusSeconds(RESEND_COOLDOWN_SECONDS))) {
            return false;
        }
        return tokenRepository.countByUserIdAndPurposeAndCreatedAtAfter(userId, Purpose.PASSWORD_RESET,
                now.minusHours(1)) < MAX_CODES_PER_HOUR;
    }
}
