package com.iiuc.ums.communication.repository;

import com.iiuc.ums.communication.entity.CalendarEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface CalendarEventRepository extends JpaRepository<CalendarEvent, Long> {
    List<CalendarEvent> findAllByOrderByStartDateAsc();
    List<CalendarEvent> findTop5ByEndDateGreaterThanEqualOrderByStartDateAsc(LocalDate date);
}
