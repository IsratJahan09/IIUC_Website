package com.iiuc.ums.home;

import com.iiuc.ums.home.content.Faculty;
import com.iiuc.ums.home.content.Program.Level;
import com.iiuc.ums.home.service.HomeContentService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HomeContentServiceTest {

    private final HomeContentService service = new HomeContentService();

    @Test
    void everyFacultyHasAtLeastOneDepartment() {
        List<Faculty> faculties = service.faculties();
        assertThat(faculties).isNotEmpty();
        assertThat(faculties).allSatisfy(f -> assertThat(f.departments()).isNotEmpty());
    }

    @Test
    void departmentCountMatchesFaculties() {
        int expected = service.faculties().stream().mapToInt(f -> f.departments().size()).sum();
        assertThat(service.departmentCount()).isEqualTo(expected);
    }

    @Test
    void departmentCodesAreUnique() {
        List<String> codes = service.faculties().stream()
                .flatMap(f -> f.departments().stream())
                .map(d -> d.code())
                .toList();
        assertThat(codes).doesNotHaveDuplicates();
    }

    @Test
    void programsAreSplitByLevel() {
        assertThat(service.programs(Level.UNDERGRADUATE)).isNotEmpty()
                .allSatisfy(p -> assertThat(p.level()).isEqualTo(Level.UNDERGRADUATE));
        assertThat(service.programs(Level.POSTGRADUATE)).isNotEmpty()
                .allSatisfy(p -> assertThat(p.level()).isEqualTo(Level.POSTGRADUATE));
        assertThat(service.programs(Level.UNDERGRADUATE).size() + service.programs(Level.POSTGRADUATE).size())
                .isEqualTo(service.programCount());
    }

    @Test
    void summarizeCutsLongTextOnAWordBoundary() {
        String body = "Course registration for Spring 2027 opens on 5 January.   Students must clear dues first.";
        assertThat(HomeContentService.summarize(body, 200)).isEqualTo(
                "Course registration for Spring 2027 opens on 5 January. Students must clear dues first.");
        assertThat(HomeContentService.summarize(body, 30)).isEqualTo("Course registration for Spring...");
        assertThat(HomeContentService.summarize(null, 30)).isEmpty();
    }
}
