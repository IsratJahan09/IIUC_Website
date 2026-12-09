package com.iiuc.ums.finance.repository;

import com.iiuc.ums.finance.entity.Payment;
import com.iiuc.ums.finance.entity.PaymentMethod;
import com.iiuc.ums.finance.entity.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    boolean existsByMethodAndTransactionRefIgnoreCase(PaymentMethod method, String transactionRef);
    List<Payment> findByStudentIdOrderBySubmittedAtDesc(Long studentId);
    List<Payment> findByInvoiceIdOrderBySubmittedAtDesc(Long invoiceId);
    List<Payment> findByStatusOrderBySubmittedAtAsc(PaymentStatus status);
    List<Payment> findTop20ByOrderBySubmittedAtDesc();
    long countByStatus(PaymentStatus status);
    boolean existsByInvoiceIdAndStatus(Long invoiceId, PaymentStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findForUpdate(@Param("id") Long id);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.invoice.id = :invoiceId and p.status = com.iiuc.ums.finance.entity.PaymentStatus.VERIFIED")
    BigDecimal sumVerified(@Param("invoiceId") Long invoiceId);

    @Query("select coalesce(sum(p.amount), 0) from Payment p where p.status = com.iiuc.ums.finance.entity.PaymentStatus.VERIFIED")
    BigDecimal totalCollected();
}
