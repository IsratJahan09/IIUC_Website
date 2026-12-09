package com.iiuc.ums.finance.repository;

import com.iiuc.ums.finance.entity.Invoice;
import com.iiuc.ums.finance.entity.InvoiceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    Optional<Invoice> findByStudentIdAndSemesterId(Long studentId, Long semesterId);
    List<Invoice> findByStudentIdOrderByCreatedAtDesc(Long studentId);
    List<Invoice> findBySemesterIdOrderByInvoiceNoAsc(Long semesterId);
    List<Invoice> findByStatusInOrderByDueDateAsc(Collection<InvoiceStatus> statuses);
    List<Invoice> findByStatusInAndDueDateBetween(Collection<InvoiceStatus> statuses, LocalDate from, LocalDate to);
    long count();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id = :id")
    Optional<Invoice> findForUpdate(@Param("id") Long id);

    @Query("select coalesce(sum(i.payable - i.paid), 0) from Invoice i where i.status <> com.iiuc.ums.finance.entity.InvoiceStatus.PAID")
    BigDecimal totalOutstanding();
}
