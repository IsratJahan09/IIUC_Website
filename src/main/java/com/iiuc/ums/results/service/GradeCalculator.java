package com.iiuc.ums.results.service;

import com.iiuc.ums.results.entity.GradeScale;
import com.iiuc.ums.shared.exception.BusinessException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/**
 * Pure grading arithmetic (no Spring, easy to test).
 * Marks: attendance 0-10, class tests / assignments 0-20, mid-term 0-30, final 0-40 (total 100).
 * GPA = sum(grade point x credits) / sum(credits), rounded to 2 decimals.
 */
public final class GradeCalculator {

    public static final BigDecimal MAX_ATTENDANCE = BigDecimal.valueOf(10);
    public static final BigDecimal MAX_CLASS_TEST = BigDecimal.valueOf(20);
    public static final BigDecimal MAX_MID = BigDecimal.valueOf(30);
    public static final BigDecimal MAX_FINAL = BigDecimal.valueOf(40);

    /** Letter grade and grade point for a total. */
    public record Grade(String letter, BigDecimal point) {
    }

    /** One course for GPA purposes. */
    public record Graded(BigDecimal credits, BigDecimal point) {
    }

    private GradeCalculator() {
    }

    public static void checkComponent(String name, BigDecimal value, BigDecimal max) {
        if (value != null && (value.signum() < 0 || value.compareTo(max) > 0)) {
            throw new BusinessException(name + " marks must be between 0 and " + max.toPlainString() + ".");
        }
    }

    public static BigDecimal total(BigDecimal att, BigDecimal ct, BigDecimal mid, BigDecimal fin) {
        if (att == null || ct == null || mid == null || fin == null) {
            return null;
        }
        return att.add(ct).add(mid).add(fin).setScale(2, RoundingMode.HALF_UP);
    }

    /** Uses the configured scale: the highest row whose minimum mark is <= total. */
    public static Grade grade(BigDecimal total, List<GradeScale> scale) {
        return scale.stream()
                .sorted(Comparator.comparing(GradeScale::getMinMark).reversed())
                .filter(row -> total.compareTo(row.getMinMark()) >= 0)
                .findFirst()
                .map(row -> new Grade(row.getLetter(), row.getGradePoint()))
                .orElse(new Grade("F", BigDecimal.ZERO));
    }

    public static BigDecimal gpa(List<Graded> courses) {
        BigDecimal credits = BigDecimal.ZERO;
        BigDecimal points = BigDecimal.ZERO;
        for (Graded g : courses) {
            credits = credits.add(g.credits());
            points = points.add(g.point().multiply(g.credits()));
        }
        return credits.signum() == 0 ? BigDecimal.ZERO.setScale(2) : points.divide(credits, 2, RoundingMode.HALF_UP);
    }
}
