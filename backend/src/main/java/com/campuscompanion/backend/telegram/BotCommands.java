package com.campuscompanion.backend.telegram;

import com.campuscompanion.backend.model.BotState;
import com.campuscompanion.backend.model.Lesson;
import com.campuscompanion.backend.model.StudyTask;
import com.campuscompanion.backend.service.DigestService;
import com.campuscompanion.backend.service.LessonService;
import com.campuscompanion.backend.service.TaskService;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;

final class BotCommands {
    static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final Map<String,String> BUTTONS = Map.of(
            TelegramApi.TODAY, "/today", TelegramApi.TOMORROW, "/tomorrow",
            TelegramApi.NEXT, "/next", TelegramApi.TASKS, "/tasks",
            TelegramApi.MORNING, "/morning", TelegramApi.HELP, "/help");
    private static final String HELP = """
            🎓 Campus Companion

            /today — план на сьогодні
            /tomorrow — план на завтра
            /next — поточна або найближча пара
            /tasks — невиконані завдання
            /done 2 — виконати завдання №2

            Додай завдання або пару
            /add завтра Здати лабораторну | Java
            /lesson сьогодні 12:00 13:20 Java | 209 | Викладач

            Замість «сьогодні» чи «завтра» можна вказати дату у форматі РРРР-ММ-ДД. Поля після | необов’язкові.

            /morning 07:30 — щоденний план за Києвом
            /stop — вимкнути розсилку""";
    private final LessonService lessons;
    private final TaskService tasks;
    private final DigestService digest;

    BotCommands(LessonService lessons, TaskService tasks, DigestService digest) {
        this.lessons = lessons;
        this.tasks = tasks;
        this.digest = digest;
    }

    BotState handle(BotState state, TelegramGateway.Update update, String pairingCode, ZonedDateTime now) {
        long offset = update.id() + 1;
        if (!update.isDirect()) return state.afterUpdate(offset, null);
        String text = update.text().strip();
        if (state.ownerId() == 0) {
            if (!text.equals("/start " + pairingCode)) return state.afterUpdate(offset, null);
            return new BotState(state.botId(), update.chat(), offset, null, null,
                    "Чат підключено. Щоб увімкнути ранковий план, надішли /morning 07:30.\n\n" + HELP);
        }
        if (update.chat() != state.ownerId()) return state.afterUpdate(offset, null);

        var parts = BUTTONS.getOrDefault(text, text).split("\\s+", 2);
        String command = parts[0].toLowerCase(Locale.ROOT);
        String arg = parts.length == 1 ? "" : parts[1].strip();
        LocalDate day = now.toLocalDate();
        try {
            if (command.equals("/stop")) {
                return state.withMorning(null).afterUpdate(offset, "Ранковий дайджест вимкнено.");
            }
            if (command.equals("/morning") && !arg.isEmpty()) {
                var time = parseTime(arg);
                return state.withMorning(time).afterUpdate(offset, "☀️ Щодня о " + TIME.format(time)
                        + " за Києвом надсилатиму план. Вимкнути — /stop.");
            }
            String reply = switch (command) {
                case "/start", "/help" -> HELP;
                case "/today" -> digest.forDate(day);
                case "/tomorrow" -> digest.forDate(day.plusDays(1));
                case "/next" -> next(now);
                case "/tasks" -> activeTasks(day);
                case "/add" -> addTask(arg, day);
                case "/done" -> complete(Long.parseLong(arg.replaceFirst("^#", "")));
                case "/lesson" -> addLesson(arg, day);
                case "/morning" -> (state.morning() == null ? "Дайджест вимкнено."
                        : "Дайджест о " + TIME.format(state.morning()) + " за Києвом.")
                        + "\nВстановити час — /morning 07:30\nВимкнути — /stop";
                default -> "Не впізнав команду. Натисни кнопку або відкрий /help.";
            };
            return state.afterUpdate(offset, reply);
        } catch (DateTimeParseException e) {
            return state.afterUpdate(offset, "Перевір дату й час. Дата — РРРР-ММ-ДД, сьогодні або завтра. Час — ГГ:ХХ.");
        } catch (NumberFormatException e) {
            return state.afterUpdate(offset, "Потрібен номер із /tasks. Наприклад, /done 2.");
        } catch (ResponseStatusException e) {
            return state.afterUpdate(offset, e.getReason());
        }
    }

    private String next(ZonedDateTime now) {
        for (var l : lessons.getAllLessons()) {
            var start = l.getDate().atTime(l.getStartTime()).atZone(KYIV);
            var end = l.getDate().atTime(l.getEndTime()).atZone(KYIV);
            if (!end.isAfter(now)) continue;
            return (start.isAfter(now) ? "Наступна пара" : "Зараз триває") + " · " + DAY.format(start)
                    + "\n" + TIME.format(start) + "–" + TIME.format(end) + "  " + l.getSubject()
                    + (l.getClassRoom().isBlank() ? "" : "\n📍 " + l.getClassRoom())
                    + (l.getTeacher().isBlank() ? "" : "\n" + l.getTeacher());
        }
        return "Попереду поки немає пар. Додай заняття через /lesson.";
    }

    private String activeTasks(LocalDate day) {
        StringBuilder result = new StringBuilder();
        for (var t : tasks.getAllTasks()) {
            if (t.completed()) continue;
            result.append('#').append(t.id()).append(" · ").append(DAY.format(t.dueDate()));
            if (t.dueDate().isBefore(day)) result.append(" · прострочено");
            if ("high".equals(t.priority())) result.append(" ❗");
            result.append("\n").append(t.title());
            if (!t.subject().isBlank()) result.append(" · ").append(t.subject());
            result.append("\n\n");
        }
        return result.isEmpty() ? "Усе виконано 🎉" : result.append("Виконано? Надішли /done і номер завдання.").toString();
    }

    private String complete(long id) {
        for (var t : tasks.getAllTasks()) {
            if (t.id() != id) continue;
            if (t.completed()) return "Це завдання вже виконано.";
            tasks.updateTask(id, new StudyTask(id, t.title(), t.subject(), t.dueDate(), true, t.priority()));
            return "✅ Виконано · " + t.title();
        }
        return "Такого номера немає. Перевір /tasks.";
    }

    private String addTask(String arg, LocalDate day) {
        String[] parts = arg.split("\\s+", 2);
        if (parts.length != 2) return "Наприклад, /add завтра Здати лабораторну | Java";
        String[] fields = parts[1].split("\\|", 2);
        var t = tasks.addTask(new StudyTask(null, fields[0], fields.length > 1 ? fields[1] : "",
                parseDay(parts[0], day), false, "normal"));
        return "Додано #" + t.id() + " · " + DAY.format(t.dueDate()) + "\n" + t.title();
    }

    private String addLesson(String arg, LocalDate day) {
        String[] parts = arg.split("\\s+", 4);
        if (parts.length != 4) return "Наприклад, /lesson завтра 08:30 09:15 Java | 209 | Викладач";
        String[] fields = parts[3].split("\\|", 3);
        var l = lessons.addLesson(new Lesson(null, fields[0], fields.length > 2 ? fields[2] : "",
                fields.length > 1 ? fields[1] : "", parseDay(parts[0], day), parseTime(parts[1]), parseTime(parts[2])));
        return "📚 Додано · " + DAY.format(l.getDate()) + " о " + TIME.format(l.getStartTime()) + "\n" + l.getSubject();
    }

    private static LocalDate parseDay(String value, LocalDate today) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "сьогодні", "today" -> today;
            case "завтра", "tomorrow" -> today.plusDays(1);
            default -> LocalDate.parse(value);
        };
    }

    private static LocalTime parseTime(String value) {
        if (!value.matches("[0-9]{2}:[0-9]{2}")) throw new DateTimeParseException("Invalid time", value, 0);
        return LocalTime.parse(value);
    }
}
