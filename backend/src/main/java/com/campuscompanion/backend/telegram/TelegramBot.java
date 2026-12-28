package com.campuscompanion.backend.telegram;

import com.campuscompanion.backend.model.BotState;
import com.campuscompanion.backend.repository.PlannerRepository;
import com.campuscompanion.backend.service.DigestService;
import com.campuscompanion.backend.service.LessonService;
import com.campuscompanion.backend.service.TaskService;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.HexFormat;

@Component
@Profile("telegram")
public final class TelegramBot implements ApplicationRunner, DisposableBean {
    private final PlannerRepository repository;
    private final DigestService digest;
    private final BotCommands commands;
    private final ObjectMapper mapper;
    private Thread worker;
    private TelegramApi api;

    public TelegramBot(PlannerRepository repository, DigestService digest, LessonService lessons,
                       TaskService tasks, ObjectMapper mapper) {
        this.repository = repository;
        this.digest = digest;
        this.commands = new BotCommands(lessons, tasks, digest);
        this.mapper = mapper;
    }

    @Override
    public void run(ApplicationArguments args) {
        String token = System.getenv("TELEGRAM_BOT_TOKEN");
        if (token == null || !token.matches("[1-9][0-9]{0,17}:[A-Za-z0-9_-]{20,200}")) {
            throw new IllegalStateException("Потрібен TELEGRAM_BOT_TOKEN від BotFather.");
        }
        long botId = Long.parseLong(token.substring(0, token.indexOf(':')));
        BotState state = repository.read().bot();
        if (state == null) {
            repository.processBotChange(unused -> BotState.initial(botId));
        } else if (state.botId() != botId) {
            throw new IllegalStateException("Цей планер прив’язано до іншого бота. Вибери окремий CAMPUS_DATA_DIR.");
        }
        String code = HexFormat.of().formatHex(new SecureRandom().generateSeed(12));
        if (repository.read().bot().ownerId() == 0) {
            System.out.println("У приватному чаті зі своїм ботом надішли одноразову команду. Не поширюй її.");
            System.out.println("/start " + code);
        } else {
            System.out.println("Чат уже прив’язано. Спробуй /today у Telegram.");
        }
        api = new TelegramApi(mapper, token);
        var loop = new BotLoop(repository, commands, digest, api, Clock.systemUTC(), code);
        worker = Thread.ofPlatform().name("campus-telegram").daemon(false).start(loop::run);
    }

    @Override
    public void destroy() throws InterruptedException {
        if (worker != null) worker.interrupt();
        if (api != null) api.close();
        if (worker != null) worker.join(3000);
    }
}
