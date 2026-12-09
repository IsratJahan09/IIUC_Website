package com.iiuc.ums.shared.security;

import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.io.Serial;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * The signed-in user as stored in the session. Holds no JPA entity, only what
 * authorisation and the page header need. Equality is by user id, so the session
 * registry can find every session of one user (used when an account is deactivated).
 */
public class UserPrincipal implements UserDetails {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String email;
    private final String passwordHash;
    private final String fullName;
    private final Role role;
    private final AccountStatus status;
    private final boolean emailVerified;
    private final LocalDateTime lockedUntil;

    public UserPrincipal(Long id, String email, String passwordHash, String fullName, Role role,
                         AccountStatus status) {
        this(id, email, passwordHash, fullName, role, status, true, null);
    }

    public UserPrincipal(Long id, String email, String passwordHash, String fullName, Role role,
                         AccountStatus status, boolean emailVerified, LocalDateTime lockedUntil) {
        this.id = id;
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.status = status;
        this.emailVerified = emailVerified;
        this.lockedUntil = lockedUntil;
    }

    public static UserPrincipal from(User user) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getPasswordHash(), user.getFullName(),
                user.getRole(), user.getStatus(), user.isEmailVerified(), user.getLockedUntil());
    }

    public boolean isEmailVerified() {
        return emailVerified;
    }

    /** Locked for a few minutes after too many wrong passwords. */
    @Override
    public boolean isAccountNonLocked() {
        return lockedUntil == null || !lockedUntil.isAfter(LocalDateTime.now());
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public AccountStatus getStatus() {
        return status;
    }

    /** First letter of the name for the avatar badge. */
    public String getInitial() {
        return fullName == null || fullName.isBlank() ? "?" : fullName.trim().substring(0, 1).toUpperCase();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.authority()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    /** Only ACTIVE accounts may sign in (form login and remember-me). */
    @Override
    public boolean isEnabled() {
        return status == AccountStatus.ACTIVE;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof UserPrincipal other && Objects.equals(id, other.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "UserPrincipal{id=" + id + ", role=" + role + "}"; // never include the hash
    }
}
