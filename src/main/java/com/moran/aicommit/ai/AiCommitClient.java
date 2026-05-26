package com.moran.aicommit.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.moran.aicommit.settings.AiCommitSettings;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public class AiCommitClient {
    private final AiCommitSettings settings;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(20))
            .build();

    public AiCommitClient(AiCommitSettings settings) {
        this.settings = settings;
    }

    public String generateCommitMessage(String prompt) throws Exception {
        AiCommitSettings.StateData state = settings.getState();
        if (AiCommitSettings.PROVIDER_LOCAL_CLI.equals(state.providerType)) {
            return new LocalCliCommitClient(settings).generateCommitMessage(prompt, null);
        }
        return sendChatCompletion(state.baseUrl, settings.getApiKey(), state.model, state.temperature, prompt);
    }

    public String testConnection(String baseUrl, String apiKey, String model, double temperature) throws Exception {
        return sendChatCompletion(baseUrl, apiKey, model, temperature, "请只回复：AICommit-Moran OK");
    }

    public List<String> listModels(String baseUrl, String apiKey) throws Exception {
        String endpoint = trimTrailingSlash(baseUrl) + "/models";
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + apiKey)
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() > 299) {
            throw new IllegalStateException("获取模型列表失败：HTTP " + response.statusCode() + "\n" + take(response.body(), 500));
        }
        List<String> models = extractModelIds(response.body());
        if (models.isEmpty()) {
            throw new IllegalStateException("模型列表为空");
        }
        return models;
    }

    private String sendChatCompletion(String baseUrl, String apiKey, String model, double temperature, String prompt) throws Exception {
        String endpoint = trimTrailingSlash(baseUrl) + "/chat/completions";
        String body = buildRequestBody(model, prompt, temperature);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(Duration.ofSeconds(60))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() > 299) {
            throw new IllegalStateException("AI 接口请求失败：HTTP " + response.statusCode() + "\n" + take(response.body(), 500));
        }
        String content = extractContent(response.body()).trim();
        if (content.isBlank()) {
            throw new IllegalStateException("AI 返回内容为空");
        }
        return content;
    }

    private String buildRequestBody(String model, String prompt, double temperature) {
        return """
                {
                  "model": %s,
                  "temperature": %s,
                  "messages": [
                    {"role": "system", "content": "你是一个资深软件工程师，擅长根据 Git diff 编写规范 commit message。"},
                    {"role": "user", "content": %s}
                  ]
                }
                """.formatted(json(model), temperature, json(prompt)).trim();
    }

    static String extractContent(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray choices = root.getAsJsonArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new IllegalStateException("AI 返回 choices 为空");
            }

            JsonObject firstChoice = choices.get(0).getAsJsonObject();
            JsonObject message = firstChoice.getAsJsonObject("message");
            if (message != null) {
                return asText(message.get("content"));
            }
            return asText(firstChoice.get("text"));
        } catch (JsonParseException | IllegalStateException ex) {
            throw new IllegalStateException("AI 返回不是有效的 Chat Completions JSON：" + ex.getMessage());
        }
    }

    private static String asText(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return "";
        }
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }
        return element.toString();
    }

    static List<String> extractModelIds(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray data = root.getAsJsonArray("data");
            List<String> result = new ArrayList<>();
            if (data == null) {
                return result;
            }
            for (JsonElement item : data) {
                if (!item.isJsonObject()) {
                    continue;
                }
                String id = asText(item.getAsJsonObject().get("id")).trim();
                if (!id.isBlank()) {
                    result.add(id);
                }
            }
            return result;
        } catch (JsonParseException | IllegalStateException ex) {
            throw new IllegalStateException("模型列表不是有效 JSON：" + ex.getMessage());
        }
    }

    private String json(String value) {
        StringBuilder sb = new StringBuilder("\"");
        String safe = value == null ? "" : value;
        for (int i = 0; i < safe.length(); i++) {
            char ch = safe.charAt(i);
            switch (ch) {
                case '\\' -> sb.append("\\\\");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> sb.append(ch);
            }
        }
        return sb.append('"').toString();
    }

    private String trimTrailingSlash(String value) {
        String result = value == null ? "" : value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private String take(String value, int length) {
        if (value == null || value.length() <= length) {
            return value == null ? "" : value;
        }
        return value.substring(0, length);
    }
}
