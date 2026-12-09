package com.iiuc.ums.shared.security;

import com.iiuc.ums.identity.repository.UserRepository;
import com.iiuc.ums.identity.service.EmailNormalizer;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads users by email for form login and remember-me.
 */
@Service
public class UmsUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public UmsUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        return userRepository.findByEmail(EmailNormalizer.normalize(email))
                .map(UserPrincipal::from)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }
}
