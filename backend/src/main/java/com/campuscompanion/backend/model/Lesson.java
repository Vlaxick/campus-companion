package com.campuscompanion.backend.model;

import java.time.LocalDate;
import java.time.LocalTime;

public class Lesson {
    private Long id;
    private String subject;
    private String teacher;
    private String classRoom;
    private LocalDate date;
    private LocalTime startTime;
    private LocalTime endTime;

    public Lesson(Long id, String subject, String teacher,
                  String classRoom, LocalDate date,
                  LocalTime startTime, LocalTime endTime) {
        this.id = id;
        this.subject = subject;
        this.teacher = teacher;
        this.classRoom = classRoom;
        this.date = date;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public Lesson() {}

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getTeacher() {
        return teacher;
    }

    public void setTeacher(String teacher) {
        this.teacher = teacher;
    }

    public String getClassRoom() {
        return classRoom;
    }

    public void setClassRoom(String classRoom) {
        this.classRoom = classRoom;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    @Override
    public String toString() {
        return "Lesson{" +
                "id=" + id +
                ", subject='" + subject + '\'' +
                ", teacher='" + teacher + '\'' +
                ", classRoom='" + classRoom + '\'' +
                ", date=" + date +
                ", startTime=" + startTime +
                ", endTime=" + endTime +
                '}';
    }
}
