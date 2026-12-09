package com.iiuc.ums.support;

import org.springframework.jdbc.core.JdbcTemplate;

/** Empties every data table (children first) so each integration test starts clean. Seed tables are kept. */
public final class TestDatabase {

    private static final String[] TABLES = {
            "ticket_messages", "support_tickets", "contact_messages", "calendar_events", "notices", "notifications",
            "results", "payments", "invoice_lines", "invoices", "waivers", "fee_structures",
            "attendance_records", "attendance_sessions", "submissions", "assignments", "course_materials",
            "enrollments", "class_schedules", "course_offerings", "program_courses", "course_prerequisites",
            "student_profiles", "courses", "programs", "semesters",
            "verification_tokens", "persistent_logins", "audit_log", "student_id_sequences", "users", "departments"
    };

    private TestDatabase() {
    }

    public static void clean(JdbcTemplate jdbc) {
        for (String table : TABLES) {
            jdbc.update("DELETE FROM " + table);
        }
    }
}
