package com.campuscompanion.backend.service;

import com.campuscompanion.backend.model.Lesson;
import com.campuscompanion.backend.repository.PlannerRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class LessonService {
    private final PlannerRepository repository;

    public LessonService(PlannerRepository repository) {
        this.repository = repository;
    }

    public List<Lesson> getAllLessons() {
        return repository.read().lessons().stream()
                .sorted(Comparator.comparing(Lesson::getDate).thenComparing(Lesson::getStartTime))
                .toList();
    }

    public List<Lesson> getLessonsByDate(LocalDate date) {
        return getAllLessons().stream()
                .filter(lesson -> lesson.getDate().equals(date))
                .toList();
    }

    public Lesson addLesson(Lesson lesson) {
        validate(lesson);
        var updated = repository.update(data -> {
            var lessons = new ArrayList<>(data.lessons());
            lessons.add(copyWithId(lesson, data.nextLessonId()));
            return new PlannerRepository.Data(lessons, data.tasks(), data.nextLessonId() + 1, data.nextTaskId(), data.bot());
        });
        return updated.lessons().getLast();
    }

    public Lesson updateLesson(Long id, Lesson lesson) {
        validate(lesson);
        Lesson replacement = copyWithId(lesson, id);
        repository.update(data -> {
            var lessons = new ArrayList<>(data.lessons());
            int index = indexOf(lessons, id);
            lessons.set(index, replacement);
            return new PlannerRepository.Data(lessons, data.tasks(), data.nextLessonId(), data.nextTaskId(), data.bot());
        });
        return replacement;
    }

    public void deleteLesson(Long id) {
        repository.update(data -> {
            var lessons = new ArrayList<>(data.lessons());
            lessons.remove(indexOf(lessons, id));
            return new PlannerRepository.Data(lessons, data.tasks(), data.nextLessonId(), data.nextTaskId(), data.bot());
        });
    }

    private static int indexOf(List<Lesson> lessons, Long id) {
        for (int i = 0; i < lessons.size(); i++) {
            if (id.equals(lessons.get(i).getId())) return i;
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Заняття не знайдено");
    }

    private static Lesson copyWithId(Lesson lesson, long id) {
        return new Lesson(id, lesson.getSubject().trim(), clean(lesson.getTeacher()), clean(lesson.getClassRoom()),
                lesson.getDate(), lesson.getStartTime(), lesson.getEndTime());
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static void validate(Lesson lesson) {
        if (lesson == null || lesson.getSubject() == null || lesson.getSubject().isBlank()
                || lesson.getDate() == null || lesson.getStartTime() == null || lesson.getEndTime() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Заповни предмет, дату та час заняття");
        }
        if (!lesson.getEndTime().isAfter(lesson.getStartTime())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Кінець заняття має бути після початку");
        }
    }
}
