package com.iiuc.ums.communication.repository;

import com.iiuc.ums.communication.entity.Notice;
import com.iiuc.ums.communication.entity.NoticeAudience;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface NoticeRepository extends JpaRepository<Notice, Long> {
    List<Notice> findTop5ByPublishedTrueAndAudienceInOrderByCreatedAtDesc(Collection<NoticeAudience> audiences);
    List<Notice> findByPublishedTrueAndAudienceInOrderByCreatedAtDesc(Collection<NoticeAudience> audiences);
    List<Notice> findAllByOrderByCreatedAtDesc();
}
