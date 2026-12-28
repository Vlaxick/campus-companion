package com.campuscompanion.backend.telegram;

import com.campuscompanion.backend.model.BotState;
import com.campuscompanion.backend.repository.PlannerRepository;
import com.campuscompanion.backend.service.DigestService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;

final class BotLoop {
    private static final Logger LOG = LoggerFactory.getLogger(BotLoop.class);
    private final PlannerRepository repository;
    private final BotCommands commands;
    private final DigestService digest;
    private final TelegramGateway gateway;
    private final Clock clock;
    private final String code;

    BotLoop(PlannerRepository repository, BotCommands commands, DigestService digest,
            TelegramGateway gateway, Clock clock, String code) {
        this.repository = repository;
        this.commands = commands;
        this.digest = digest;
        this.gateway = gateway;
        this.clock = clock.withZone(BotCommands.KYIV);
        this.code = code;
    }

    void run() {
        int retry = 1;
        while (!Thread.currentThread().isInterrupted()) {
            try {
                cycle();
                retry = 1;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException e) {
                // HTTP errors may contain the URL with the token. Do not log exceptions or bodies.
                int delay = retry;
                if (e instanceof TelegramGateway.ApiError error) {
                    delay = Math.max(delay, error.retryAfter);
                    LOG.warn("Telegram status {}. Retry in {} s. Check token (401) or another poller/webhook (409).",
                            error.code, delay);
                } else {
                    LOG.warn("Bot error ({}). Retrying in {} s.", e.getClass().getSimpleName(), delay);
                }
                retry = Math.min(60, retry * 2);
                try {
                    Thread.sleep(Duration.ofSeconds(delay));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    void cycle() throws IOException, InterruptedException {
        flushReply();
        for (var update : gateway.poll(state().offset())) {
            if (update.id() < state().offset()) continue;
            repository.processBotChange(s -> commands.handle(s, update, code, ZonedDateTime.now(clock)));
            flushReply();
        }
        queueMorning();
        flushReply();
    }

    private BotState state() {
        return repository.read().bot();
    }

    private void queueMorning() {
        var s = state();
        if (s.ownerId() == 0 || s.morning() == null) return;
        var now = ZonedDateTime.now(clock);
        var day = now.toLocalDate();
        if (day.equals(s.lastDigest())) return;
        var scheduled = day.atTime(s.morning()).atZone(BotCommands.KYIV);
        // Catch up after a short delay, but never send a morning message hours late.
        if (now.isBefore(scheduled) || !now.isBefore(scheduled.plusHours(1))) return;
        repository.processBotChange(old -> new BotState(old.botId(), old.ownerId(), old.offset(),
                old.morning(), day, digest.forDate(day)));
    }

    private void flushReply() throws IOException, InterruptedException {
        while (state().pendingReply() != null) {
            var current = state();
            String text = current.pendingReply();
            int end = Math.min(4000, text.length());
            if (end < text.length()) {
                int newline = text.lastIndexOf('\n', end - 1);
                if (newline >= 2000) end = newline + 1;
                else if (Character.isHighSurrogate(text.charAt(end - 1))) end--;
            }
            try {
                gateway.send(current.ownerId(), text.substring(0, end));
            } catch (TelegramGateway.ApiError error) {
                if (error.code != 403 && error.code != 400) throw error;
                LOG.warn("Telegram rejected message ({}). Dropping undeliverable reply.", error.code);
                repository.processBotChange(s -> (error.code == 403 ? s.withMorning(null) : s)
                        .afterUpdate(s.offset(), null));
                return;
            }
            String rest = end == text.length() ? null : text.substring(end);
            repository.processBotChange(s -> s.afterUpdate(s.offset(), rest));
            if (rest != null) Thread.sleep(1050);
        }
    }
}
