package com.iiuc.ums.identity.service;

import com.iiuc.ums.identity.dto.UserView;
import com.iiuc.ums.shared.config.AppProperties;
import com.iiuc.ums.shared.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Secure first-run setup of the initial administrator.
 * <ul>
 *   <li>Only works while no administrator exists; afterwards /setup returns 404.</li>
 *   <li>Requires the one-time token from the UMS_SETUP_TOKEN environment variable (24+ characters),
 *       compared in constant time. The token is never logged or shown.</li>
 *   <li>A lock makes two simultaneous setup requests impossible.</li>
 * </ul>
 */
@Service
public class SetupService {

    private static final Logger log = LoggerFactory.getLogger(SetupService.class);

    public static final int MIN_TOKEN_LENGTH = 24;

    private final UserAccountService accountService;
    private final AppProperties properties;
    private final ReentrantLock lock = new ReentrantLock();

    public SetupService(UserAccountService accountService, AppProperties properties) {
        this.accountService = accountService;
        this.properties = properties;
    }

    /** True while the system still needs its first administrator. */
    public boolean isSetupOpen() {
        return !accountService.adminExists();
    }

    /** True when a usable setup token has been configured. */
    public boolean isTokenConfigured() {
        String token = properties.setup().token();
        return token != null && token.length() >= MIN_TOKEN_LENGTH;
    }

    public UserView createFirstAdmin(String suppliedToken, String fullName, String email, String password) {
        lock.lock();
        try {
            if (!isSetupOpen()) {
                throw new BusinessException("Setup has already been completed.");
            }
            if (!isTokenConfigured()) {
                throw new BusinessException("Setup is disabled: UMS_SETUP_TOKEN is not configured.");
            }
            if (!tokenMatches(suppliedToken)) {
                log.warn("First-admin setup attempted with an invalid token");
                throw new BusinessException("The setup token is not correct.");
            }
            UserView admin = accountService.createFirstAdmin(fullName, email, password);
            log.info("First administrator account created (user id {})", admin.id());
            return admin;
        } finally {
            lock.unlock();
        }
    }

    private boolean tokenMatches(String supplied) {
        if (supplied == null) {
            return false;
        }
        byte[] expected = properties.setup().token().getBytes(StandardCharsets.UTF_8);
        byte[] actual = supplied.trim().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }
}
