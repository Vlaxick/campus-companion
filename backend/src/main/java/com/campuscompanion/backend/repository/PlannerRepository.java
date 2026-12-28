package com.campuscompanion.backend.repository;

import com.campuscompanion.backend.model.BotState;
import com.campuscompanion.backend.model.Lesson;
import com.campuscompanion.backend.model.StudyTask;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.function.UnaryOperator;

@Repository
public class PlannerRepository {
    public record Data(List<Lesson> lessons, List<StudyTask> tasks,
                       long nextLessonId, long nextTaskId, BotState bot) {
        public Data {
            lessons = List.copyOf(lessons);
            tasks = List.copyOf(tasks);
        }
    }

    private final ObjectMapper mapper;
    private final Path file;
    private Data data;
    private boolean inTransaction;

    public PlannerRepository(ObjectMapper mapper, String directory) {
        this(mapper, directory, true);
    }

    @Autowired
    public PlannerRepository(ObjectMapper mapper, @Value("${campus.data-dir:./data}") String directory,
                             @Value("${campus.seed-demo:true}") boolean seedDemo) {
        this.mapper = mapper;
        this.file = Path.of(directory).resolve("planner.json").toAbsolutePath();
        try {
            Files.createDirectories(file.getParent());
            if (Files.exists(file)) {
                this.data = mapper.readValue(file.toFile(), Data.class);
            } else {
                this.data = seedDemo ? seed() : new Data(List.of(), List.of(), 1, 1, null);
                save(data);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not open planner data at " + file, e);
        }
    }

    public synchronized Data read() {
        return data;
    }

    public synchronized Data update(UnaryOperator<Data> change) {
        Data updated = change.apply(data);
        if (!inTransaction) save(updated);
        data = updated;
        return updated;
    }

    // Commit the command, the Telegram offset and its reply in a single file replacement.
    // A redelivered update must never insert a second lesson or task.
    public synchronized void processBotChange(UnaryOperator<BotState> command) {
        if (inTransaction) throw new IllegalStateException("Nested bot change");
        Data before = data;
        inTransaction = true;
        try {
            BotState state = command.apply(before.bot());
            Data updated = new Data(data.lessons(), data.tasks(), data.nextLessonId(), data.nextTaskId(), state);
            save(updated);
            data = updated;
        } catch (RuntimeException | Error ex) {
            data = before;
            throw ex;
        } finally {
            inTransaction = false;
        }
    }

    private void save(Data updated) {
        Path temp = null;
        try {
            temp = Files.createTempFile(file.getParent(), "planner-", ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(temp.toFile(), updated);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not save planner data", e);
        } finally {
            if (temp != null) {
                try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
            }
        }
    }

    private static Data seed() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Europe/Kyiv"));
        return new Data(List.of(
                new Lesson(1L, "Java", "Ростислав Любомирович", "Кабінет 209", today,
                        LocalTime.of(8, 30), LocalTime.of(9, 15)),
                new Lesson(2L, "Вишмат", "Єлизаветта Миколаївна", "Кабінет 9-3", today,
                        LocalTime.of(9, 25), LocalTime.of(10, 10)),
                new Lesson(3L, "Дискретна математика", "Валь", "Кабінет 305", today,
                        LocalTime.of(10, 20), LocalTime.of(11, 5))
        ), List.of(
                new StudyTask(1L, "Доробити лабораторну", "Java", today, false, "high"),
                new StudyTask(2L, "Повторити конспект", "Дискретна математика", today.plusDays(2), false, "normal")
        ), 4, 3, null);
    }
}
