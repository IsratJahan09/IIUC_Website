package com.iiuc.ums.results;

import com.iiuc.ums.results.entity.GradeScale;
import com.iiuc.ums.results.service.GradeCalculator;
import com.iiuc.ums.shared.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GradeCalculatorTest {

    /** Same rows as the V7 migration (UGC uniform grading). */
    static List<GradeScale> ugcScale() {
        Object[][] rows = {{80, "A+", "4.00"}, {75, "A", "3.75"}, {70, "A-", "3.50"}, {65, "B+", "3.25"}, {60, "B", "3.00"},
                {55, "B-", "2.75"}, {50, "C+", "2.50"}, {45, "C", "2.25"}, {40, "D", "2.00"}, {0, "F", "0.00"}};
        List<GradeScale> scale = new ArrayList<>();
        for (Object[] r : rows) {
            GradeScale g = new GradeScale();
            g.setMinMark(BigDecimal.valueOf((Integer) r[0]));
            g.setLetter((String) r[1]);
            g.setGradePoint(new BigDecimal((String) r[2]));
            scale.add(g);
        }
        return scale;
    }

    private static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void totalIsTheSumOfAllFourComponents() {
        assertThat(GradeCalculator.total(d("9"), d("18"), d("25.5"), d("35"))).isEqualByComparingTo("87.5");
        assertThat(GradeCalculator.total(d("9"), null, d("25"), d("35"))).isNull();
    }

    @Test
    void gradesFollowTheUgcBoundaries() {
        List<GradeScale> scale = ugcScale();
        assertThat(GradeCalculator.grade(d("80"), scale).letter()).isEqualTo("A+");
        assertThat(GradeCalculator.grade(d("79.99"), scale).letter()).isEqualTo("A");
        assertThat(GradeCalculator.grade(d("40"), scale).letter()).isEqualTo("D");
        assertThat(GradeCalculator.grade(d("39.5"), scale).letter()).isEqualTo("F");
        assertThat(GradeCalculator.grade(d("62"), scale).point()).isEqualByComparingTo("3.00");
    }

    @Test
    void componentOutsideItsRangeIsRejected() {
        assertThatThrownBy(() -> GradeCalculator.checkComponent("Mid-term", d("31"), GradeCalculator.MAX_MID))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> GradeCalculator.checkComponent("Final", d("-1"), GradeCalculator.MAX_FINAL))
                .isInstanceOf(BusinessException.class);
        GradeCalculator.checkComponent("Final", d("40"), GradeCalculator.MAX_FINAL);
    }

    @Test
    void gpaIsCreditWeighted() {
        BigDecimal gpa = GradeCalculator.gpa(List.of(
                new GradeCalculator.Graded(d("3"), d("4.00")),
                new GradeCalculator.Graded(d("1.5"), d("3.00")),
                new GradeCalculator.Graded(d("3"), d("2.50"))));
        // (12 + 4.5 + 7.5) / 7.5 = 3.20
        assertThat(gpa).isEqualByComparingTo("3.20");
        assertThat(GradeCalculator.gpa(List.of())).isEqualByComparingTo("0.00");
    }
}
