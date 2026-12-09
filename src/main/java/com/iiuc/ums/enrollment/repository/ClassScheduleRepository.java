package com.iiuc.ums.enrollment.repository;

import com.iiuc.ums.enrollment.entity.ClassSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.DayOfWeek;
import java.util.Collection;
import java.util.List;

public interface ClassScheduleRepository extends JpaRepository<ClassSchedule, Long> {
    List<ClassSchedule> findByOfferingIdOrderByDayOfWeekAscStartTimeAsc(Long offeringId);
    List<ClassSchedule> findByOfferingIdIn(Collection<Long> offeringIds);
    List<ClassSchedule> findByOfferingSemesterIdAndDayOfWeek(Long semesterId, DayOfWeek dayOfWeek);
}
