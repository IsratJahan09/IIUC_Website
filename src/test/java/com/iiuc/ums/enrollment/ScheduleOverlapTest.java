package com.iiuc.ums.enrollment;

import com.iiuc.ums.enrollment.entity.ClassSchedule;
import com.iiuc.ums.enrollment.service.OfferingService;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

class ScheduleOverlapTest {

    private static ClassSchedule slot(DayOfWeek day, String start, String end) {
        ClassSchedule s = new ClassSchedule();
        s.setDayOfWeek(day);
        s.setStartTime(LocalTime.parse(start));
        s.setEndTime(LocalTime.parse(end));
        return s;
    }

    @Test
    void overlappingClassesOnTheSameDayClash() {
        assertThat(OfferingService.overlaps(slot(DayOfWeek.SATURDAY, "08:30", "10:00"),
                slot(DayOfWeek.SATURDAY, "09:30", "11:00"))).isTrue();
        assertThat(OfferingService.overlaps(slot(DayOfWeek.SATURDAY, "08:30", "11:00"),
                slot(DayOfWeek.SATURDAY, "09:00", "10:00"))).isTrue();
    }

    @Test
    void backToBackClassesAndOtherDaysDoNotClash() {
        assertThat(OfferingService.overlaps(slot(DayOfWeek.SATURDAY, "08:30", "10:00"),
                slot(DayOfWeek.SATURDAY, "10:00", "11:30"))).isFalse();
        assertThat(OfferingService.overlaps(slot(DayOfWeek.SATURDAY, "08:30", "10:00"),
                slot(DayOfWeek.SUNDAY, "08:30", "10:00"))).isFalse();
    }

    @Test
    void weekStartsOnSaturdayAsInBangladesh() {
        assertThat(OfferingService.WEEK_ORDER.get(0)).isEqualTo(DayOfWeek.SATURDAY);
        assertThat(OfferingService.WEEK_ORDER).hasSize(7);
    }
}
