package com.campuscompanion.backend.service;

import com.campuscompanion.backend.model.StudyTask;
import com.campuscompanion.backend.repository.PlannerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class TaskService {
    private final PlannerRepository repository;

    public TaskService(PlannerRepository repository) {
        this.repository = repository;
    }

    public List<StudyTask> getAllTasks() {
        return repository.read().tasks().stream()
                .sorted(Comparator.comparing(StudyTask::completed).thenComparing(StudyTask::dueDate))
                .toList();
    }

    public StudyTask addTask(StudyTask task) {
        validate(task);
        var updated = repository.update(data -> {
            var tasks = new ArrayList<>(data.tasks());
            tasks.add(copyWithId(task, data.nextTaskId()));
            return new PlannerRepository.Data(data.lessons(), tasks, data.nextLessonId(), data.nextTaskId() + 1, data.bot());
        });
        return updated.tasks().getLast();
    }

    public StudyTask updateTask(Long id, StudyTask task) {
        validate(task);
        var replacement = copyWithId(task, id);
        repository.update(data -> {
            var tasks = new ArrayList<>(data.tasks());
            tasks.set(indexOf(tasks, id), replacement);
            return new PlannerRepository.Data(data.lessons(), tasks, data.nextLessonId(), data.nextTaskId(), data.bot());
        });
        return replacement;
    }

    public void deleteTask(Long id) {
        repository.update(data -> {
            var tasks = new ArrayList<>(data.tasks());
            tasks.remove(indexOf(tasks, id));
            return new PlannerRepository.Data(data.lessons(), tasks, data.nextLessonId(), data.nextTaskId(), data.bot());
        });
    }

    private static int indexOf(List<StudyTask> tasks, Long id) {
        for (int i = 0; i < tasks.size(); i++) {
            if (id.equals(tasks.get(i).id())) return i;
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Завдання не знайдено");
    }

    private static StudyTask copyWithId(StudyTask task, long id) {
        return new StudyTask(id, task.title().trim(), task.subject() == null ? "" : task.subject().trim(),
                task.dueDate(), task.completed(), "high".equals(task.priority()) ? "high" : "normal");
    }

    private static void validate(StudyTask task) {
        if (task == null || task.title() == null || task.title().isBlank() || task.dueDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Заповни назву завдання та дедлайн");
        }
        if (task.priority() != null && !List.of("high", "normal").contains(task.priority())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Невідомий пріоритет");
        }
    }
}
