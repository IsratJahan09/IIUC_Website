package com.iiuc.ums.communication.service;

import com.iiuc.ums.communication.entity.Notification;
import com.iiuc.ums.communication.repository.NotificationRepository;
import com.iiuc.ums.shared.exception.ResourceNotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;

/**
 * In-app notifications (bell icon). Joins the caller's transaction, so a notification is stored
 * only if the action that caused it succeeds.
 */
@Service
@Transactional(readOnly = true)
public class NotificationService {

    private final NotificationRepository repository;
    private final Clock clock;

    public NotificationService(NotificationRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public void notify(Long userId, String title, String message, String link) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setTitle(truncate(title, 200));
        n.setMessage(truncate(message, 500));
        n.setLink(link);
        repository.save(n);
    }

    @Transactional
    public void notifyAll(Collection<Long> userIds, String title, String message, String link) {
        for (Long id : userIds) {
            notify(id, title, message, link);
        }
    }

    public long unreadCount(Long userId) {
        return repository.countByUserIdAndReadAtIsNull(userId);
    }

    public Page<Notification> list(Long userId, int page) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(Math.max(page, 0), 20));
    }

    /** Marks one notification read and returns its link (only the owner may do this). */
    @Transactional
    public String open(Long notificationId, Long userId) {
        Notification n = repository.findById(notificationId)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (n.getReadAt() == null) {
            n.setReadAt(LocalDateTime.now(clock));
        }
        return n.getLink() == null || !n.getLink().startsWith("/") ? "/notifications" : n.getLink();
    }

    @Transactional
    public void markAllRead(Long userId) {
        repository.markAllRead(userId, LocalDateTime.now(clock));
    }

    private static String truncate(String s, int max) {
        return s == null ? null : (s.length() > max ? s.substring(0, max - 1) + "…" : s);
    }
}
