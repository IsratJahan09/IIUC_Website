package com.iiuc.ums.identity;

import com.iiuc.ums.identity.entity.StudentIdSequence;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class StudentIdGeneratorTest {

    private static String format(String prefix, int year, int number) throws Exception {
        Method m = Class.forName("com.iiuc.ums.identity.service.StudentIdGenerator")
                .getDeclaredMethod("format", String.class, int.class, int.class);
        m.setAccessible(true);
        return (String) m.invoke(null, prefix, year, number);
    }

    @Test
    void formatsPrefixYearAndZeroPaddedNumber() throws Exception {
        assertThat(format("S", 2026, 1)).isEqualTo("S2600001");
        assertThat(format("S", 2027, 12345)).isEqualTo("S2712345");
        assertThat(format("C", 2030, 42)).isEqualTo("C3000042");
    }

    @Test
    void numbersBeyondFiveDigitsStayUnique() throws Exception {
        assertThat(format("S", 2026, 100000)).isEqualTo("S26100000");
    }

    @Test
    void sequenceHandsOutConsecutiveNumbers() {
        StudentIdSequence sequence = new StudentIdSequence(2026);
        assertThat(sequence.takeNext()).isEqualTo(1);
        assertThat(sequence.takeNext()).isEqualTo(2);
        assertThat(sequence.getNextValue()).isEqualTo(3);
    }
}
