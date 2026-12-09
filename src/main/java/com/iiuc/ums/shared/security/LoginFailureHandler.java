package com.iiuc.ums.shared.security;

import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.service.UserAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Wrong email and wrong password share one generic message. Each wrong password counts towards
 * the temporary lock (5 attempts -> 15 minutes). Status messages appear only after a correct password.
 */
@Component
public class LoginFailureHandler implements AuthenticationFailureHandler {

    private final UserAccountService accountService;
    private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();

    public LoginFailureHandler(UserAccountService accountService) {
        this.accountService = accountService;
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        if (exception instanceof BadCredentialsException) {
            accountService.recordFailedLogin(request.getParameter("email"));
        }
        redirectStrategy.sendRedirect(request, response, "/login?" + reasonFor(exception));
    }

    static String reasonFor(AuthenticationException exception) {
        if (exception instanceof LockedException) {
            return "locked";
        }
        if (exception instanceof DisabledException) {
            String status = exception.getMessage();
            if (AccountStatusChecker.UNVERIFIED.equals(status)) {
                return "unverified";
            }
            if (AccountStatus.PENDING_APPROVAL.name().equals(status)) {
                return "pending";
            }
            if (AccountStatus.REJECTED.name().equals(status)) {
                return "rejected";
            }
            return "deactivated";
        }
        return "error";
    }
}
