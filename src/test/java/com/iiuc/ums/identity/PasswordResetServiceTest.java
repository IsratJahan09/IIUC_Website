package com.iiuc.ums.identity;

import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import com.iiuc.ums.identity.entity.VerificationToken;
import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.identity.repository.VerificationTokenRepository;
import com.iiuc.ums.identity.service.PasswordResetService;
import com.iiuc.ums.identity.service.PasswordResetService.Outcome;
import com.iiuc.ums.shared.audit.AuditService;
import com.iiuc.ums.shared.config.AppProperties;
import com.iiuc.ums.shared.mail.EmailMessage;
import com.iiuc.ums.shared.security.OtpGenerator;
import com.iiuc.ums.shared.security.RateLimiter;
import com.iiuc.ums.shared.security.SessionInvalidator;
import com.iiuc.ums.shared.security.TokenHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PasswordResetServiceTest {

    @Mock private UserRepository users;
    @Mock private VerificationTokenRepository tokens;
    @Mock private OtpGenerator otp;
    @Mock private PasswordEncoder encoder;
    @Mock private SessionInvalidator sessions;
    @Mock private ApplicationEventPublisher events;
    @Mock private AuditService audit;

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
    private final TokenHasher hasher = new TokenHasher(new AppProperties(null, null, null, null, null, null, null, null,
            null, null, null, null, new AppProperties.Otp("unit-test-secret-0123456789-abcdefghijklmnop"), null));
    private PasswordResetService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(users, tokens, hasher, otp, new RateLimiter(clock), encoder, sessions, events,
                audit, clock);
        user = new User("Sadia Islam", "sadia@iiuc.ac.bd", "HASH", null, Role.STUDENT, AccountStatus.ACTIVE);
        when(users.findByEmail("sadia@iiuc.ac.bd")).thenReturn(Optional.of(user));
        when(otp.sixDigits()).thenReturn("482913");
    }

    @Test
    void theCodeIsStoredOnlyAsAHashAndExpiresInFiveMinutes() {
        service.requestCode("Sadia@IIUC.ac.bd", "10.0.0.1");

        ArgumentCaptor<VerificationToken> saved = ArgumentCaptor.forClass(VerificationToken.class);
        verify(tokens).save(saved.capture());
        assertThat(saved.getValue().getTokenHash()).isNotEqualTo("482913").hasSize(64);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(LocalDateTime.now(clock).plusMinutes(5));
        ArgumentCaptor<Object> mail = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(mail.capture());
        assertThat(((EmailMessage) mail.getValue()).to()).isEqualTo("sadia@iiuc.ac.bd");
        assertThat(mail.getValue().toString()).doesNotContain("482913"); // safe to log
    }

    @Test
    void unknownEmailGetsTheSameSilentTreatment() {
        when(users.findByEmail("nobody@iiuc.ac.bd")).thenReturn(Optional.empty());
        service.requestCode("nobody@iiuc.ac.bd", "10.0.0.2");
        verify(tokens, never()).save(any());
        verify(events, never()).publishEvent(any());
    }

    @Test
    void requestsFromOneAddressAreRateLimited() {
        when(users.findByEmail(any())).thenReturn(Optional.empty());
        for (int i = 0; i < 30; i++) {
            service.requestCode("x" + i + "@iiuc.ac.bd", "10.0.0.3");
        }
        // after the per-IP limit the user lookup is not even attempted
        verify(users, org.mockito.Mockito.atMost(10)).findByEmail(any());
    }

    @Test
    void correctCodeWorksOnceAndWrongCodesAreCounted() {
        LocalDateTime now = LocalDateTime.now(clock);
        VerificationToken token = new VerificationToken(7L, VerificationToken.Purpose.PASSWORD_RESET,
                hasher.hash("482913"), now.minusMinutes(1), now.plusMinutes(4));
        when(users.findByEmail("sadia@iiuc.ac.bd")).thenReturn(Optional.of(user));
        when(tokens.findTopByUserIdAndPurposeOrderByCreatedAtDesc(any(), eq(VerificationToken.Purpose.PASSWORD_RESET)))
                .thenReturn(Optional.of(token));

        assertThat(service.checkCode("sadia@iiuc.ac.bd", "111111").outcome()).isEqualTo(Outcome.WRONG_CODE);
        assertThat(service.checkCode("sadia@iiuc.ac.bd", "482913").outcome()).isEqualTo(Outcome.VALID);
        assertThat(service.checkCode("sadia@iiuc.ac.bd", "482913").outcome()).isEqualTo(Outcome.EXPIRED_OR_USED);
    }

    @Test
    void expiredCodeIsRefused() {
        LocalDateTime now = LocalDateTime.now(clock);
        VerificationToken old = new VerificationToken(7L, VerificationToken.Purpose.PASSWORD_RESET,
                hasher.hash("482913"), now.minusMinutes(6), now.minusMinutes(1));
        when(tokens.findTopByUserIdAndPurposeOrderByCreatedAtDesc(any(), any())).thenReturn(Optional.of(old));
        assertThat(service.checkCode("sadia@iiuc.ac.bd", "482913").outcome()).isEqualTo(Outcome.EXPIRED_OR_USED);
    }

    @Test
    void tooManyWrongCodesInvalidateTheCode() {
        LocalDateTime now = LocalDateTime.now(clock);
        VerificationToken token = new VerificationToken(7L, VerificationToken.Purpose.PASSWORD_RESET,
                hasher.hash("482913"), now, now.plusMinutes(5));
        when(tokens.findTopByUserIdAndPurposeOrderByCreatedAtDesc(any(), any())).thenReturn(Optional.of(token));
        for (int i = 0; i < PasswordResetService.MAX_WRONG_ATTEMPTS; i++) {
            service.checkCode("sadia@iiuc.ac.bd", "000000");
        }
        assertThat(service.checkCode("sadia@iiuc.ac.bd", "482913").outcome()).isEqualTo(Outcome.EXPIRED_OR_USED);
        verify(sessions, never()).signOutEverywhere(anyLong(), any());
    }
}
