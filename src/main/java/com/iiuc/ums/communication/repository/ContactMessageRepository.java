package com.iiuc.ums.communication.repository;

import com.iiuc.ums.communication.entity.ContactMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContactMessageRepository extends JpaRepository<ContactMessage, Long> {
    List<ContactMessage> findAllByOrderByHandledAscCreatedAtDesc();
    long countByHandledFalse();
}
