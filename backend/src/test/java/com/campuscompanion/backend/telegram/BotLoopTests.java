package com.campuscompanion.backend.telegram;

import com.campuscompanion.backend.model.BotState;
import com.campuscompanion.backend.repository.PlannerRepository;
import com.campuscompanion.backend.service.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BotLoopTests {
    private static final long OWNER = 5_000_000_012L;
    private static final String CODE = "test-only-pair";
    private static final ZonedDateTime NOW = ZonedDateTime.of(2031, 2, 12, 7, 30, 0, 0, BotCommands.KYIV);
    private final FakeGateway api = new FakeGateway();
    private PlannerRepository repo;

    private static class FakeGateway implements TelegramGateway {
        List<Update> inbox = new ArrayList<>();
        List<String> sent = new ArrayList<>();
        boolean fail;
        public List<Update> poll(long offset) {
            var result = List.copyOf(inbox);
            inbox.clear();
            return result;
        }
        public void send(long chat, String text) throws IOException {
            assertEquals(OWNER, chat);
            assertTrue(text.length() <= 4096);
            if (fail) throw new IOException("offline");
            sent.add(text);
        }
        void queue(long update, String text) {
            inbox.add(new Update(update, OWNER, OWNER, "private", text));
        }
    }

    private BotLoop start(Path dir, ZonedDateTime time) {
        repo = new PlannerRepository(JsonMapper.builder().build(), dir.toString());
        if (repo.read().bot() == null) repo.processBotChange(s -> BotState.initial(1234));
        var lessons = new LessonService(repo);
        var tasks = new TaskService(repo);
        var digest = new DigestService(lessons, tasks);
        return new BotLoop(repo, new BotCommands(lessons,tasks,digest), digest, api,
                Clock.fixed(time.toInstant(), ZoneOffset.UTC), CODE);
    }

    @Test
    void pairingAndIsolation(@TempDir Path dir) throws Exception {
        var loop = start(dir, NOW);
        api.queue(1,"/start");
        api.queue(2,"/start wrong");
        api.inbox.add(new TelegramGateway.Update(3, OWNER, -123,"group","/start " + CODE));
        api.queue(4,"/add завтра Чужий запис");
        loop.cycle();
        assertTrue(api.sent.isEmpty());
        assertEquals(0,repo.read().bot().ownerId());
        api.queue(5,"/start " + CODE);
        api.inbox.add(new TelegramGateway.Update(6, 987,987,"private","/start " + CODE));
        api.inbox.add(new TelegramGateway.Update(7, 987,987,"private","/tasks"));
        api.inbox.add(new TelegramGateway.Update(8, OWNER,-123,"group","/today"));
        loop.cycle();
        assertEquals(1, api.sent.size());
        assertEquals(OWNER, repo.read().bot().ownerId());
        assertEquals(2,repo.read().tasks().size());
        assertFalse(Files.readString(dir.resolve("planner.json")).contains(CODE));
    }

    @Test
    void commandsAndDates(@TempDir Path dir) throws Exception {
        var loop = start(dir,NOW);
        api.queue(1,"/start " + CODE);
        api.queue(2,"/lesson сьогодні 07:00 08:20 Практична робота | 107 | Олена");
        api.queue(3,TelegramApi.NEXT);
        api.queue(4,"/add завтра Здати звіт | Java");
        api.queue(5,TelegramApi.TOMORROW);
        api.queue(6,TelegramApi.TASKS);
        api.queue(7,"/done #3");
        api.queue(8,"/tomorrow");
        api.queue(9,"/lesson завтра 11:00 09:00 Bad");
        api.queue(10,"/morning 25:99");
        api.queue(11,"/add 2031-02-30 Невалідна дата");
        loop.cycle();
        assertTrue(api.sent.get(2).contains("Зараз триває"));
        assertTrue(api.sent.get(2).contains("107"));
        assertTrue(api.sent.get(4).contains("Здати звіт"));
        assertTrue(api.sent.get(5).contains("13.02.2031"));
        assertFalse(api.sent.get(7).contains("Здати звіт"));
        assertTrue(api.sent.get(8).contains("після початку"));
        assertNull(repo.read().bot().morning());
        assertEquals(4, repo.read().lessons().size());
        assertEquals(3, repo.read().tasks().size());
        assertTrue(repo.read().tasks().getLast().completed());
    }

    @Test
    void retryAfterRestartDoesNotRepeatMutation(@TempDir Path dir) throws Exception {
        var loop = start(dir, NOW);
        api.queue(1,"/start " + CODE);
        loop.cycle();
        api.fail = true;
        api.queue(2,"/add сьогодні Retry");
        assertThrows(IOException.class,loop::cycle);
        api.fail = false;
        api.queue(2,"/add сьогодні Retry");
        start(dir,NOW).cycle();
        assertEquals(3,repo.read().tasks().size());
        assertEquals(2,api.sent.size());
        assertTrue(api.sent.getLast().contains("Retry"));
        assertNull(repo.read().bot().pendingReply());
    }

    @Test
    void morningOncePerKyivDateAndStop(@TempDir Path dir) throws Exception {
        var loop = start(dir,NOW.minusMinutes(1));
        api.queue(1,"/start " + CODE);
        api.queue(2,"/morning 07:30");
        loop.cycle();
        assertEquals(2,api.sent.size());
        start(dir,NOW).cycle();
        assertTrue(api.sent.getLast().contains("План на"));
        start(dir,NOW.plusMinutes(5)).cycle();
        assertEquals(3,api.sent.size());
        start(dir,NOW.plusDays(1).plusHours(3)).cycle();
        assertEquals(3,api.sent.size());
        start(dir,NOW.plusDays(2)).cycle();
        assertEquals(4,api.sent.size());
        api.queue(3,"/stop");
        start(dir,NOW.plusDays(3)).cycle();
        start(dir,NOW.plusDays(4)).cycle();
        assertEquals(5,api.sent.size());
        assertNull(repo.read().bot().morning());
    }

    @Test
    void legacyDataAndRollback(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("planner.json"),
                "{\"lessons\":[],\"tasks\":[],\"nextLessonId\":44,\"nextTaskId\":12}");
        var loop = start(dir,NOW);
        api.queue(1,"/start " + CODE);
        api.queue(2,"/add today Read");
        loop.cycle();
        assertEquals(12L,repo.read().tasks().getFirst().id());
        assertThrows(IllegalStateException.class, () -> repo.processBotChange(state -> {
            new TaskService(repo).deleteTask(12L);
            throw new IllegalStateException();
        }));
        assertEquals(1,repo.read().tasks().size());
        assertEquals(1,startAndRead(dir).tasks().size());
    }

    @Test
    void telegramPayloadAndErrorHandling(@TempDir Path dir) throws Exception {
        var mapper = JsonMapper.builder().build();
        var fresh = new PlannerRepository(mapper, dir.toString(), false);
        assertTrue(fresh.read().tasks().isEmpty());
        assertTrue(fresh.read().lessons().isEmpty());
        var payload = mapper.readTree("""
                {"ok":true,"result":[
                  {"update_id":1,"message":{"from":{"id":5000000012},"chat":{"id":5000000012,"type":"private"},"text":"/today"}},
                  {"update_id":2,"message":{"chat":{"id":-100,"type":"group"},"text":"/tasks"}},
                  {"update_id":3,"edited_message":{"text":"/add today Invalid"}}]}
                """);
        var updates = TelegramApi.parseUpdates(TelegramApi.parseResponse(200, payload));
        assertEquals(OWNER, updates.getFirst().sender());
        assertEquals("/today", updates.getFirst().text());
        assertTrue(updates.getFirst().isDirect());
        assertFalse(updates.get(1).isDirect());
        assertFalse(updates.getLast().isDirect());
        var error = mapper.readTree("""
                {"ok":false,"error_code":429,"parameters":{"retry_after":34}}
                """);
        var failure = assertThrows(TelegramGateway.ApiError.class, () -> TelegramApi.parseResponse(429,error));
        assertEquals(34, failure.retryAfter);
    }

    private PlannerRepository.Data startAndRead(Path dir) {
        return new PlannerRepository(JsonMapper.builder().build(),dir.toString()).read();
    }
}
