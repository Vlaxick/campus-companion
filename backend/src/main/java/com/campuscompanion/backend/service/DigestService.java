package com.campuscompanion.backend.service;

import org.springframework.stereotype.Service;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class DigestService {
    private final LessonService lessons;
    private final TaskService tasks;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("uk-UA"));
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public DigestService(LessonService lessons, TaskService tasks) {
        this.lessons = lessons;
        this.tasks = tasks;
    }

    public String forDate(LocalDate date) {
        var dayLessons = lessons.getLessonsByDate(date);
        var dueTasks = tasks.getAllTasks().stream()
                .filter(task -> !task.completed() && !task.dueDate().isAfter(date)).toList();
        var text = new StringBuilder("☀️ План на ").append(date.format(DAY)).append("\n\n📚 Пари\n");
        if (dayLessons.isEmpty()) text.append("Пар немає.\n");
        dayLessons.forEach(lesson -> text.append(lesson.getStartTime().format(TIME)).append("–")
                .append(lesson.getEndTime().format(TIME)).append("  ").append(lesson.getSubject())
                .append(lesson.getClassRoom().isBlank() ? "" : " · " + lesson.getClassRoom()).append("\n"));
        text.append("\n✅ Завдання\n");
        if (dueTasks.isEmpty()) text.append("Немає термінових завдань.");
        dueTasks.forEach(task -> text.append("• #").append(task.id()).append(" ").append(task.title())
                .append(task.dueDate().isBefore(date) ? " (прострочено)" : "").append("\n"));
        return text.toString().strip();
    }
}
