package com.iiuc.ums.shared.security;

import com.iiuc.ums.shared.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.RememberMeAuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Web security: who may open which URL, how login / logout / remember-me work,
 * session handling and security headers. CSRF protection is ON for every form.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    public static final String REMEMBER_ME_COOKIE = "ums-remember-me";
    public static final String REMEMBER_ME_PARAMETER = "remember-me";

    static final String[] PUBLIC_PATHS = {
            "/", "/contact", "/status", "/api/status",
            "/login", "/register", "/register/**", "/setup",
            "/forgot-password", "/forgot-password/**", "/verify-email", "/verify-email/**",
            "/access-denied", "/error",
            "/css/**", "/js/**", "/images/**", "/webjars/**", "/favicon.ico"
    };

    private static final String CONTENT_SECURITY_POLICY =
            "default-src 'self'; img-src 'self' data: https:; style-src 'self'; script-src 'self'; "
                    + "font-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; "
                    + "frame-ancestors 'none'";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   UmsUserDetailsService userDetailsService,
                                                   PasswordEncoder passwordEncoder,
                                                   PersistentTokenRepository tokenRepository,
                                                   SessionRegistry sessionRegistry,
                                                   LoginSuccessHandler successHandler,
                                                   LoginFailureHandler failureHandler,
                                                   AppProperties properties) throws Exception {
        String rememberMeKey = rememberMeKey(properties.security().rememberMeKey());

        // Password is checked first; account status only afterwards (no status leak without the password).
        DaoAuthenticationProvider passwordProvider = new DaoAuthenticationProvider();
        passwordProvider.setUserDetailsService(userDetailsService);
        passwordProvider.setPasswordEncoder(passwordEncoder);
        passwordProvider.setPreAuthenticationChecks(user -> { });
        passwordProvider.setPostAuthenticationChecks(new AccountStatusChecker());

        // Explicit manager (no hidden parent manager with default checks).
        ProviderManager authenticationManager = new ProviderManager(
                passwordProvider, new RememberMeAuthenticationProvider(rememberMeKey));

        http
                .authenticationManager(authenticationManager)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(PUBLIC_PATHS).permitAll()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers("/student/**").hasRole("STUDENT")
                        .requestMatchers("/instructor/**").hasRole("INSTRUCTOR")
                        .requestMatchers("/staff/**").hasRole("STAFF")
                        .requestMatchers("/office/**").hasAnyRole("ADMIN", "STAFF")
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("email")
                        .passwordParameter("password")
                        .successHandler(successHandler)
                        .failureHandler(failureHandler)
                        .permitAll())
                .rememberMe(remember -> remember
                        .key(rememberMeKey)
                        .tokenRepository(tokenRepository)
                        .userDetailsService(userDetailsService)
                        .tokenValiditySeconds(properties.security().rememberMeDays() * 24 * 60 * 60)
                        .rememberMeParameter(REMEMBER_ME_PARAMETER)
                        .rememberMeCookieName(REMEMBER_ME_COOKIE))
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID", REMEMBER_ME_COOKIE)
                        .permitAll())
                .sessionManagement(session -> session
                        .sessionFixation(fixation -> fixation.changeSessionId())
                        .maximumSessions(-1)                 // unlimited, but tracked in the registry
                        .sessionRegistry(sessionRegistry)
                        .expiredUrl("/login?expired"))
                .exceptionHandling(ex -> ex.accessDeniedPage("/access-denied"))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CONTENT_SECURITY_POLICY))
                        .referrerPolicy(ref -> ref.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .frameOptions(frame -> frame.deny()));
        return http.build();
    }

    /**
     * Uses UMS_REMEMBER_ME_KEY when it is set (32+ characters). Otherwise a random key is generated
     * at start-up; persistent tokens in the database still work, only the in-memory key differs.
     */
    static String rememberMeKey(String configured) {
        if (configured != null && configured.length() >= 32) {
            return configured;
        }
        if (configured != null && !configured.isBlank()) {
            log.warn("UMS_REMEMBER_ME_KEY is shorter than 32 characters; using a random key instead.");
        }
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
