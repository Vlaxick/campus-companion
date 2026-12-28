package com.campuscompanion.backend.controller;

import com.campuscompanion.backend.model.StudyTask;
import com.campuscompanion.backend.service.TaskService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {
    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    public List<StudyTask> getAllTasks() {
        return taskService.getAllTasks();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StudyTask addTask(@RequestBody StudyTask task) {
        return taskService.addTask(task);
    }

    @PutMapping("/{id}")
    public StudyTask updateTask(@PathVariable("id") Long id, @RequestBody StudyTask task) {
        return taskService.updateTask(id, task);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTask(@PathVariable("id") Long id) {
        taskService.deleteTask(id);
    }
}
