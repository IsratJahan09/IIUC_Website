package com.iiuc.ums.home.service;

import com.iiuc.ums.home.content.Department;
import com.iiuc.ums.home.content.Faculty;
import com.iiuc.ums.home.content.Program;
import com.iiuc.ums.home.content.Program.Level;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Supplies the public homepage content.
 * <p>
 * Phase 1 keeps this content in code on purpose: there is no database business logic yet.
 * In later phases faculties, departments and programs come from the academics module,
 * (notices come from the communication module).
 */
@Service
public class HomeContentService {

    public static final int FOUNDED_YEAR = 1995;
    public static final int CAMPUS_ACRES = 40;

    private static final List<Faculty> FACULTIES = List.of(
            new Faculty("FSE", "Faculty of Science and Engineering", "cpu", List.of(
                    new Department("CSE", "Computer Science and Engineering"),
                    new Department("EEE", "Electrical and Electronic Engineering"),
                    new Department("ETE", "Electronic and Telecommunication Engineering"),
                    new Department("CCE", "Computer and Communication Engineering"),
                    new Department("CE", "Civil Engineering"),
                    new Department("PHARM", "Pharmacy"))),
            new Faculty("FSIS", "Faculty of Shariah and Islamic Studies", "book", List.of(
                    new Department("QSIS", "Qur'anic Sciences and Islamic Studies"),
                    new Department("DIS", "Da'wah and Islamic Studies"),
                    new Department("SHIS", "Sciences of Hadith and Islamic Studies"))),
            new Faculty("FBS", "Faculty of Business Studies", "briefcase", List.of(
                    new Department("DBA", "Business Administration"))),
            new Faculty("FAH", "Faculty of Arts and Humanities", "journal-text", List.of(
                    new Department("ELL", "English Language and Literature"),
                    new Department("ALL", "Arabic Language and Literature"))),
            new Faculty("FL", "Faculty of Law", "bank", List.of(
                    new Department("LAW", "Law"))),
            new Faculty("FSS", "Faculty of Social Science", "people", List.of(
                    new Department("EB", "Economics and Banking"))));

    private static final List<Program> PROGRAMS = List.of(
            new Program("B.Sc. in Computer Science and Engineering", "CSE", Level.UNDERGRADUATE, "Science and Engineering"),
            new Program("B.Sc. in Electrical and Electronic Engineering", "EEE", Level.UNDERGRADUATE, "Science and Engineering"),
            new Program("B.Sc. in Electronic and Telecommunication Engineering", "ETE", Level.UNDERGRADUATE, "Science and Engineering"),
            new Program("B.Sc. in Computer and Communication Engineering", "CCE", Level.UNDERGRADUATE, "Science and Engineering"),
            new Program("B.Sc. in Civil Engineering", "CE", Level.UNDERGRADUATE, "Science and Engineering"),
            new Program("Bachelor of Pharmacy (Hons)", "B.Pharm", Level.UNDERGRADUATE, "Science and Engineering"),
            new Program("Bachelor of Business Administration", "BBA", Level.UNDERGRADUATE, "Business Studies"),
            new Program("Bachelor of Laws (Hons)", "LL.B", Level.UNDERGRADUATE, "Law"),
            new Program("BSS (Hons) in Economics and Banking", "EB", Level.UNDERGRADUATE, "Social Science"),
            new Program("BA (Hons) in Qur'anic Sciences and Islamic Studies", "QSIS", Level.UNDERGRADUATE, "Shariah and Islamic Studies"),
            new Program("BA (Hons) in Da'wah and Islamic Studies", "DIS", Level.UNDERGRADUATE, "Shariah and Islamic Studies"),
            new Program("BA (Hons) in Sciences of Hadith and Islamic Studies", "SHIS", Level.UNDERGRADUATE, "Shariah and Islamic Studies"),
            new Program("Master of Business Administration", "MBA", Level.POSTGRADUATE, "Business Studies"),
            new Program("Master of Bank Management", "MBM", Level.POSTGRADUATE, "Business Studies"),
            new Program("Master of Laws", "LL.M", Level.POSTGRADUATE, "Law"),
            new Program("MSS in Economics and Banking", "MSS-EB", Level.POSTGRADUATE, "Social Science"),
            new Program("MA in Qur'anic Sciences and Islamic Studies", "MQSIS", Level.POSTGRADUATE, "Shariah and Islamic Studies"),
            new Program("MA in Da'wah and Islamic Studies", "MDIS", Level.POSTGRADUATE, "Shariah and Islamic Studies"),
            new Program("MA in Sciences of Hadith and Islamic Studies", "MSHIS", Level.POSTGRADUATE, "Shariah and Islamic Studies"),
            new Program("MA in Islamic Studies", "MIS", Level.POSTGRADUATE, "Shariah and Islamic Studies"));

    public List<Faculty> faculties() {
        return FACULTIES;
    }

    public int departmentCount() {
        return FACULTIES.stream().mapToInt(f -> f.departments().size()).sum();
    }

    public List<Program> programs(Level level) {
        return PROGRAMS.stream().filter(p -> p.level() == level).toList();
    }

    public int programCount() {
        return PROGRAMS.size();
    }

    /** Plain-text summary of a notice body for cards: first {@code max} characters on a word boundary. */
    public static String summarize(String body, int max) {
        if (body == null) {
            return "";
        }
        String text = body.replaceAll("\\s+", " ").trim();
        if (text.length() <= max) {
            return text;
        }
        int cut = text.lastIndexOf(' ', max);
        return text.substring(0, cut > max / 2 ? cut : max) + "...";
    }
}
