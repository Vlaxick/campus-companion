package com.campuscompanion.backend.telegram;

import java.io.IOException;
import java.util.List;

interface TelegramGateway {
    record Update(long id, long sender, long chat, String type, String text) {
        boolean isDirect() {
            return sender > 0 && sender == chat && "private".equals(type) && !text.isBlank();
        }
    }

    List<Update> poll(long offset) throws IOException, InterruptedException;
    void send(long chat, String text) throws IOException, InterruptedException;

    class ApiError extends IOException {
        final int code;
        final int retryAfter;
        ApiError(int code, int retryAfter) {
            super("Telegram API status " + code);
            this.code = code;
            this.retryAfter = retryAfter;
        }
    }
}
