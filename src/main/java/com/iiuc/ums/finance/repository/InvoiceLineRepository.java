package com.iiuc.ums.finance.repository;

import com.iiuc.ums.finance.entity.InvoiceLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InvoiceLineRepository extends JpaRepository<InvoiceLine, Long> {
    List<InvoiceLine> findByInvoiceIdOrderByIdAsc(Long invoiceId);
    void deleteByInvoiceId(Long invoiceId);
}
