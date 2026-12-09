package com.iiuc.ums.coursework.repository;

import com.iiuc.ums.coursework.entity.CourseMaterial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface CourseMaterialRepository extends JpaRepository<CourseMaterial, Long> {
    List<CourseMaterial> findByOfferingIdOrderByCreatedAtDesc(Long offeringId);
    List<CourseMaterial> findTop10ByOfferingIdInOrderByCreatedAtDesc(Collection<Long> offeringIds);
}
