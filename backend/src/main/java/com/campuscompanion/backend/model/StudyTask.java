package com.campuscompanion.backend.model;

import java.time.LocalDate;

public record StudyTask(Long id, String title, String subject, LocalDate dueDate,
                        boolean completed, String priority) {
}
