package com.campuscompanion.backend.model;

import java.time.LocalDate;
import java.time.LocalTime;

/** One personal planner, one private chat. Never persist the bot token or pairing code. */
public record BotState(long botId, long ownerId, long offset, LocalTime morning, LocalDate lastDigest,
                       String pendingReply) {
    public static BotState initial(long botId) {
        return new BotState(botId, 0, 0, null, null, null);
    }

    public BotState afterUpdate(long nextOffset, String reply) {
        return new BotState(botId, ownerId, nextOffset, morning, lastDigest, reply);
    }

    public BotState withMorning(LocalTime time) {
        return new BotState(botId, ownerId, offset, time, lastDigest, pendingReply);
    }
}
