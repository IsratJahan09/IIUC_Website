package com.iiuc.ums.shared.security;

import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.stereotype.Component;

/**
 * Signs a user out everywhere: ends their open sessions and deletes their remember-me tokens.
 * Called when an account is deactivated (and, in Phase 3, after a password reset).
 */
@Component
public class SessionInvalidator {

    private final SessionRegistry sessionRegistry;
    private final PersistentTokenRepository tokenRepository;

    public SessionInvalidator(SessionRegistry sessionRegistry, PersistentTokenRepository tokenRepository) {
        this.sessionRegistry = sessionRegistry;
        this.tokenRepository = tokenRepository;
    }

    public void signOutEverywhere(Long userId, String email) {
        tokenRepository.removeUserTokens(email);
        for (Object principal : sessionRegistry.getAllPrincipals()) {
            if (principal instanceof UserPrincipal user && user.getId().equals(userId)) {
                for (SessionInformation session : sessionRegistry.getAllSessions(user, false)) {
                    session.expireNow();
                }
            }
        }
    }
}
