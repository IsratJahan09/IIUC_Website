package com.iiuc.ums.identity.repository;

import com.iiuc.ums.identity.entity.AccountStatus;
import com.iiuc.ums.identity.entity.Role;
import com.iiuc.ums.identity.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    /** Callers pass a normalised (lower-case, trimmed) email. */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> findByStudentIdIgnoreCase(String studentId);

    boolean existsByEmployeeIdIgnoreCase(String employeeId);

    boolean existsByRole(Role role);

    long countByRole(Role role);

    long countByStatus(AccountStatus status);

    long countByRoleAndStatus(Role role, AccountStatus status);

    List<User> findByRoleAndStatusOrderByFullNameAsc(Role role, AccountStatus status);

    List<User> findByRoleInAndStatusOrderByFullNameAsc(Collection<Role> roles, AccountStatus status);

    List<User> findByRoleAndStatus(Role role, AccountStatus status);

    /**
     * Admin user search. Every filter is optional; {@code q} must already be lower-case and
     * wrapped in % wildcards. Parameters are bound, never concatenated (no SQL injection).
     */
    @Query("""
            select u from User u
            where (:role is null or u.role = :role)
              and (:status is null or u.status = :status)
              and (:q is null
                   or lower(u.fullName) like :q
                   or lower(u.email) like :q
                   or lower(u.studentId) like :q
                   or lower(u.employeeId) like :q)
            """)
    Page<User> search(@Param("role") Role role,
                      @Param("status") AccountStatus status,
                      @Param("q") String q,
                      Pageable pageable);
}
