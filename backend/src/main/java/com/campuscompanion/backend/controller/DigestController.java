package com.campuscompanion.backend.controller;

import com.campuscompanion.backend.service.LessonService;
import com.campuscompanion.backend.service.TaskService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@RestController
@RequestMapping("/api/digest")
public class DigestController {
    private final LessonService lessons;
    private final TaskService tasks;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("uk-UA"));
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    public record Digest(String text) {}

    public DigestController(LessonService lessons, TaskService tasks) {
        this.lessons = lessons;
        this.tasks = tasks;
    }

    @GetMapping
    public Digest getDigest(@RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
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
        dueTasks.forEach(task -> text.append("• ").append(task.title())
                .append(task.dueDate().isBefore(date) ? " (прострочено)" : "").append("\n"));
        return new Digest(text.toString().strip());
    }
}
