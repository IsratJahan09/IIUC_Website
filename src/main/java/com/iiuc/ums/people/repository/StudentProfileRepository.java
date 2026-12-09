package com.iiuc.ums.people.repository;

import com.iiuc.ums.people.entity.StudentProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {
    Optional<StudentProfile> findByUserId(Long userId);

    /** [department code, department name, number of active students] */
    @Query("""
            select p.program.department.code, p.program.department.name, count(p)
            from StudentProfile p
            where p.user.status = com.iiuc.ums.identity.entity.AccountStatus.ACTIVE
            group by p.program.department.code, p.program.department.name
            order by p.program.department.code
            """)
    List<Object[]> countActiveStudentsByDepartment();
}
