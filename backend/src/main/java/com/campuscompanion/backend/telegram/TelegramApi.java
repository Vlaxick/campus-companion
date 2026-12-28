package com.campuscompanion.backend.telegram;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class TelegramApi implements TelegramGateway, AutoCloseable {
    static final String TODAY = "📚 Сьогодні", TOMORROW = "🗓 Завтра", TASKS = "📝 Завдання";
    static final String NEXT = "⏱ Наступна пара", MORNING = "☀️ Дайджест", HELP = "💡 Допомога";
    private static final Map<String, Object> KEYBOARD = Map.of(
            "keyboard", List.of(List.of(TODAY, TOMORROW), List.of(NEXT, TASKS), List.of(MORNING, HELP)),
            "resize_keyboard", true, "is_persistent", true);
    private final ObjectMapper mapper;
    private final String base;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    TelegramApi(ObjectMapper mapper, String token) {
        this.mapper = mapper;
        this.base = "https://api.telegram.org/bot" + token + "/";
    }

    @Override
    public List<Update> poll(long offset) throws IOException, InterruptedException {
        var result = call("getUpdates", Map.of("offset", offset, "timeout", 20,
                "limit", 50, "allowed_updates", List.of("message")));
        return parseUpdates(result);
    }

    static List<Update> parseUpdates(JsonNode result) throws IOException {
        if (!result.isArray()) throw new IOException("Invalid update list");
        var updates = new ArrayList<Update>();
        for (var node : result) {
            var message = node.path("message");
            var chat = message.path("chat");
            updates.add(new Update(node.path("update_id").asLong(), message.path("from").path("id").asLong(),
                    chat.path("id").asLong(), chat.path("type").asString(""), message.path("text").asString("")));
        }
        return updates;
    }

    @Override
    public void send(long chat, String text) throws IOException, InterruptedException {
        call("sendMessage", Map.of("chat_id", chat, "text", text, "reply_markup", KEYBOARD));
    }

    private JsonNode call(String method, Map<String, ?> body) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(base + method))
                .timeout(Duration.ofSeconds(35)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body))).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        return parseResponse(response.statusCode(), mapper.readTree(response.body()));
    }

    static JsonNode parseResponse(int status, JsonNode json) throws IOException {
        if (json == null) throw new IOException("Empty Telegram response");
        if (status != 200 || !json.path("ok").asBoolean()) {
            throw new ApiError(json.path("error_code").asInt(status),
                    json.path("parameters").path("retry_after").asInt(0));
        }
        return json.path("result");
    }

    @Override public void close() { client.shutdownNow(); }
}
