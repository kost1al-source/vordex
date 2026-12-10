package com.politmod.integration;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.politmod.config.PolitConfig;
import com.politmod.data.Nation;
import com.politmod.data.NationSavedData;
import net.minecraft.server.MinecraftServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Асинхронный мост между Minecraft-сервером и Discord-ботом (синхронизация войн и уведомления в #новости).
 */
public final class WarBotBridge {
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(4))
            .build();
    private static final AtomicBoolean POLLING = new AtomicBoolean(false);

    private WarBotBridge() {
    }

    public static void sendDiscordWarNews(String message) {
        String baseUrl = PolitConfig.BOT_API_URL.get();
        if (baseUrl == null || baseUrl.isBlank()) {
            return;
        }
        String url = baseUrl.trim().replaceAll("/+$", "") + "/api/war/event";
        JsonObject payload = new JsonObject();
        payload.addProperty("message", message);

        CompletableFuture.runAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                        .build();
                CLIENT.send(req, HttpResponse.BodyHandlers.discarding());
            } catch (Exception ignored) {
            }
        });
    }

    public static void syncNationsAsync(MinecraftServer server) {
        String baseUrl = PolitConfig.BOT_API_URL.get();
        if (baseUrl == null || baseUrl.isBlank()) {
            return;
        }
        String url = baseUrl.trim().replaceAll("/+$", "") + "/api/nations/sync";
        NationSavedData data = NationSavedData.get(server);
        JsonArray arr = new JsonArray();
        for (Nation n : data.getAllNations()) {
            JsonObject obj = new JsonObject();
            obj.addProperty("name", n.getName());
            obj.addProperty("tag", n.getTag());
            arr.add(obj);
        }
        JsonObject payload = new JsonObject();
        payload.add("nations", arr);

        CompletableFuture.runAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(5))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                        .build();
                CLIENT.send(req, HttpResponse.BodyHandlers.discarding());
            } catch (Exception ignored) {
            }
        });
    }

    public static void pollWarsAsync(MinecraftServer server) {
        String baseUrl = PolitConfig.BOT_API_URL.get();
        if (baseUrl == null || baseUrl.isBlank() || !POLLING.compareAndSet(false, true)) {
            return;
        }
        String url = baseUrl.trim().replaceAll("/+$", "") + "/api/wars";
        CompletableFuture.runAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();
                HttpResponse<String> res = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 200) {
                    JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
                    if (root.has("wars") && root.get("wars").isJsonArray()) {
                        JsonArray arr = root.getAsJsonArray("wars");
                        server.execute(() -> {
                            NationSavedData data = NationSavedData.get(server);
                            for (JsonElement el : arr) {
                                if (!el.isJsonObject()) continue;
                                JsonObject w = el.getAsJsonObject();
                                String wid = w.has("id") ? w.get("id").getAsString() : "";
                                String att = w.has("attacker_name") ? w.get("attacker_name").getAsString() : "";
                                String def = w.has("defender_name") ? w.get("defender_name").getAsString() : "";
                                long startTs = w.has("battle_start_ts") ? w.get("battle_start_ts").getAsLong() : 0L;
                                long endTs = w.has("battle_end_ts") ? w.get("battle_end_ts").getAsLong() : 0L;
                                String status = w.has("status") ? w.get("status").getAsString() : "scheduled";
                                String cb = w.has("casus_belli") ? w.get("casus_belli").getAsString() : "";
                                data.upsertSyncedWar(wid, att, def, startTs, endTs, status, cb);
                            }
                        });
                    }
                }
            } catch (Exception ignored) {
            } finally {
                POLLING.set(false);
            }
        });
    }
}
