package com.iiuc.ums.shared.security;

import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsChecker;

/**
 * Runs AFTER the password has been checked (see SecurityConfig), so the login page only reveals
 * "locked / unverified / pending / deactivated / rejected" to someone who knows the correct password.
 * The exception message carries a reason code for {@link LoginFailureHandler}.
 */
public class AccountStatusChecker implements UserDetailsChecker {

    public static final String UNVERIFIED = "UNVERIFIED";

    @Override
    public void check(UserDetails user) {
        if (!user.isAccountNonLocked()) {
            throw new LockedException("LOCKED");
        }
        if (user instanceof UserPrincipal principal) {
            if (!principal.isEmailVerified()) {
                throw new DisabledException(UNVERIFIED);
            }
            if (!principal.isEnabled()) {
                throw new DisabledException(principal.getStatus().name());
            }
        }
        if (!user.isEnabled()) {
            throw new DisabledException("DEACTIVATED");
        }
    }
}
