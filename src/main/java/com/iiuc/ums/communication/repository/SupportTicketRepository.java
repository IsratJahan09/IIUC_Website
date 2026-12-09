package com.iiuc.ums.communication.repository;

import com.iiuc.ums.communication.entity.SupportTicket;
import com.iiuc.ums.communication.entity.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface SupportTicketRepository extends JpaRepository<SupportTicket, Long> {
    List<SupportTicket> findByCreatedByIdOrderByUpdatedAtDesc(Long userId);
    List<SupportTicket> findByStatusInOrderByUpdatedAtDesc(Collection<TicketStatus> statuses);
    List<SupportTicket> findAllByOrderByUpdatedAtDesc();
    long countByStatusIn(Collection<TicketStatus> statuses);
}
