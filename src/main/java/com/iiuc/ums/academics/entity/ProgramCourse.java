package com.iiuc.ums.academics.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A course in a program's curriculum, at a given level (1st..8th semester).
 * Generated from tools/gen_entities.py to match the Flyway migration for table "program_courses".
 */
@Entity
@Table(name = "program_courses")
public class ProgramCourse {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "program_id")
    private Program program;

    @ManyToOne
    @JoinColumn(name = "course_id")
    private Course course;

    @Column(name = "level_semester")
    private int levelSemester;

    public ProgramCourse() {
    }

    public Long getId() {
        return id;
    }

    public Program getProgram() {
        return program;
    }

    public void setProgram(Program program) {
        this.program = program;
    }

    public Course getCourse() {
        return course;
    }

    public void setCourse(Course course) {
        this.course = course;
    }

    public int getLevelSemester() {
        return levelSemester;
    }

    public void setLevelSemester(int levelSemester) {
        this.levelSemester = levelSemester;
    }
}
