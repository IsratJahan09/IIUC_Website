package com.iiuc.ums.finance.repository;

import com.iiuc.ums.finance.entity.FeeStructure;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FeeStructureRepository extends JpaRepository<FeeStructure, Long> {
    List<FeeStructure> findByProgramIdAndActiveTrue(Long programId);
    List<FeeStructure> findAllByOrderByProgramCodeAscFeeTypeAsc();
}
