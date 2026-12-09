package com.iiuc.ums.shared.security;

import com.iiuc.ums.identity.service.UserAccountService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.RedirectStrategy;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * After a successful form login: record the time and go to the user's own dashboard.
 */
@Component
public class LoginSuccessHandler implements AuthenticationSuccessHandler {

    private final UserAccountService accountService;
    private final RedirectStrategy redirectStrategy = new DefaultRedirectStrategy();

    public LoginSuccessHandler(UserAccountService accountService) {
        this.accountService = accountService;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        UserPrincipal principal = (UserPrincipal) authentication.getPrincipal();
        accountService.recordLogin(principal.getId());
        redirectStrategy.sendRedirect(request, response, principal.getRole().getDashboardPath());
    }
}
