package me.bbb908.alwyn.Engines;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.bbb908.alwyn.Alwyn;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * HTTP client for the mcaimcloud aim detector.
 *
 * <p>The API expects batches of complete 30-rotation windows. This client always
 * sends exactly {@link #WINDOWS_PER_REQUEST} windows per request.</p>
 */
public final class AimCloudClient {

    public static final String API_URL = "https://api.gamebridgebot.xyz/v1/predict";

    public static final int WINDOW_SIZE = 30;
    public static final int WINDOWS_PER_REQUEST = 3;

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient httpClient;
    private final ExecutorService executor;
    private final Set<UUID> warnedOps = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean warningTaskQueued = new AtomicBoolean();

    private volatile Settings settings;
    private volatile boolean outageActive;
    private volatile String lastFailureReason;
    private volatile boolean closed;

    public AimCloudClient(FileConfiguration config) {
        this.settings = Settings.fromConfig(config);

        AtomicInteger threadId = new AtomicInteger();
        ThreadFactory threadFactory = runnable -> {
            Thread thread = new Thread(runnable, "Alwyn-AimCloud-" + threadId.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };

        this.executor = Executors.newFixedThreadPool(2, threadFactory);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .executor(executor)
                .build();
    }

    public Settings getSettings() {
        return settings;
    }

    public void reload(FileConfiguration config) {
        this.settings = Settings.fromConfig(config);
        resetFailureState();
    }

    /**
     * @return true when a usable API key has been configured.
     */
    public boolean canSend() {
        return settings.hasApiKey();
    }

    /**
     * Sends exactly three 30-rotation windows to the detector.
     */
    public CompletableFuture<Prediction> predict(List<List<Rotation>> windows) {
        if (windows.size() != WINDOWS_PER_REQUEST) {
            return CompletableFuture.failedFuture(new IllegalArgumentException(
                    "expected " + WINDOWS_PER_REQUEST + " windows, got " + windows.size()));
        }

        JsonArray windowArray = new JsonArray();
        for (List<Rotation> window : windows) {
            if (window.size() != WINDOW_SIZE) {
                return CompletableFuture.failedFuture(new IllegalArgumentException(
                        "expected " + WINDOW_SIZE + " rotations per window, got " + window.size()));
            }

            JsonArray rotations = new JsonArray();
            for (Rotation rotation : window) {
                JsonObject object = new JsonObject();
                object.addProperty("deltaYaw", rotation.deltaYaw());
                object.addProperty("deltaPitch", rotation.deltaPitch());
                object.addProperty("accelYaw", rotation.accelYaw());
                object.addProperty("accelPitch", rotation.accelPitch());
                rotations.add(object);
            }
            windowArray.add(rotations);
        }

        JsonObject payload = new JsonObject();
        payload.add("windows", windowArray);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(API_URL))
                .timeout(REQUEST_TIMEOUT)
                .header("x-api-key", settings.apiKey())
                .header("content-type", "application/json")
                .header("user-agent", "Alwyn-AimCloud")
                .POST(HttpRequest.BodyPublishers.ofString(payload.toString()))
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    Prediction prediction = parsePrediction(
                            response.statusCode(), response.body(), windows.size());
                    notifySuccess();
                    return prediction;
                });
    }

    public void close() {
        closed = true;
        executor.shutdownNow();
    }

    /**
     * Marks an API outage and warns every online operator once. Operators who
     * join while the outage is active are warned once via {@link #notifyOpOnJoin}.
     * The state is reset by a successful API response or by {@link #reload}.
     */
    public void notifyFailure(String reason) {
        if (closed) {
            return;
        }

        String cleanedReason = cleanReason(reason);

        if (!settings.warnOpsOnFailure()) {
            return;
        }

        if (outageActive) {
            lastFailureReason = cleanedReason;
            return;
        }

        outageActive = true;
        lastFailureReason = cleanedReason;

        if (Bukkit.isPrimaryThread()) {
            sendFailureWarnings();
            return;
        }

        if (!warningTaskQueued.compareAndSet(false, true)) {
            return;
        }

        try {
            Bukkit.getScheduler().runTask(Alwyn.instance, () -> {
                try {
                    sendFailureWarnings();
                } finally {
                    warningTaskQueued.set(false);
                }
            });
        } catch (RuntimeException e) {
            warningTaskQueued.set(false);
        }
    }

    /**
     * Warns an operator who joins during an active API outage.
     */
    public void notifyOpOnJoin(Player player) {
        if (closed || !outageActive || !settings.warnOpsOnFailure() || !player.isOp()) {
            return;
        }

        String reason = lastFailureReason;
        if (reason == null) {
            return;
        }

        UUID uuid = player.getUniqueId();
        if (warnedOps.contains(uuid)) {
            return;
        }

        try {
            player.sendMessage(failureMessage(reason));
            warnedOps.add(uuid);
        } catch (RuntimeException ignored) {
            // The next failure or join will try again.
        }
    }

    private void notifySuccess() {
        if (closed) {
            return;
        }

        outageActive = false;
        lastFailureReason = null;
        warnedOps.clear();
    }

    private void resetFailureState() {
        outageActive = false;
        lastFailureReason = null;
        warnedOps.clear();
    }

    private void sendFailureWarnings() {
        if (closed || !outageActive || !settings.warnOpsOnFailure()) {
            return;
        }

        String reason = lastFailureReason == null ? "Unknown error" : lastFailureReason;
        String message = failureMessage(reason);

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.isOp()) {
                continue;
            }

            UUID uuid = player.getUniqueId();
            if (warnedOps.contains(uuid)) {
                continue;
            }

            try {
                player.sendMessage(message);
                warnedOps.add(uuid);
            } catch (RuntimeException ignored) {
                // Keep warning the remaining operators.
            }
        }
    }

    private static String failureMessage(String reason) {
        return "§cAlwyn §0» §cAI API failure: §f" + reason;
    }

    private static String cleanReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return "Unknown error";
        }

        String cleaned = reason.replace('\n', ' ').replace('\r', ' ').trim();
        return cleaned.length() > 200 ? cleaned.substring(0, 200) + "..." : cleaned;
    }

    private static Prediction parsePrediction(int statusCode, String body, int requestedWindows) {
        JsonObject root = null;
        try {
            JsonElement element = JsonParser.parseString(body);
            if (element != null && element.isJsonObject()) {
                root = element.getAsJsonObject();
            }
        } catch (RuntimeException ignored) {
            // The error path below reports the invalid body.
        }

        if (statusCode < 200 || statusCode >= 300) {
            throw new CompletionException(new IllegalStateException(describeError(statusCode, root, body)));
        }

        if (root == null) {
            throw new CompletionException(new IllegalStateException("API returned a non-object body"));
        }

        JsonElement probabilityElement = root.get("probability");
        if (probabilityElement == null
                || !probabilityElement.isJsonPrimitive()
                || !probabilityElement.getAsJsonPrimitive().isNumber()) {
            throw new CompletionException(new IllegalStateException("API response is missing probability"));
        }

        double probability = probabilityElement.getAsDouble();
        int windowCount = optionalInt(root, "windowCount", requestedWindows);
        List<Double> windowProbabilities = parseWindowProbabilities(root);

        return new Prediction(
                probability,
                optionalDouble(root, "minWindowProbability", probability),
                optionalDouble(root, "maxWindowProbability", probability),
                optionalDouble(root, "stdDev", 0.0),
                windowCount,
                optionalBoolean(root, "isCheater", probability >= 0.5),
                optionalString(root, "label", "unknown"),
                optionalDouble(root, "confidence", probability),
                optionalDouble(root, "threshold", 0.5),
                windowProbabilities
        );
    }

    private static String describeError(int statusCode, JsonObject root, String body) {
        StringBuilder message = new StringBuilder("API request failed with HTTP ").append(statusCode);

        if (root != null && root.has("error") && root.get("error").isJsonObject()) {
            JsonObject error = root.getAsJsonObject("error");
            String code = optionalString(error, "code", null);
            String errorMessage = optionalString(error, "message", null);
            if (code != null) {
                message.append(" (").append(code).append(')');
            }
            if (errorMessage != null) {
                message.append(": ").append(errorMessage);
            }
            return message.toString();
        }

        if (body != null && !body.isBlank()) {
            String trimmed = body.trim();
            message.append(": ").append(trimmed.length() > 200 ? trimmed.substring(0, 200) + "..." : trimmed);
        }

        return message.toString();
    }

    private static List<Double> parseWindowProbabilities(JsonObject root) {
        List<Double> probabilities = new ArrayList<>();
        JsonElement element = root.get("windowProbabilities");
        if (element == null || !element.isJsonArray()) {
            return probabilities;
        }

        for (JsonElement windowProbability : element.getAsJsonArray()) {
            if (!windowProbability.isJsonPrimitive()) {
                continue;
            }
            try {
                probabilities.add(windowProbability.getAsDouble());
            } catch (RuntimeException ignored) {
                // Skip malformed entries; the averaged probability is authoritative.
            }
        }

        return probabilities;
    }

    private static double optionalDouble(JsonObject root, String key, double fallback) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsDouble();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static int optionalInt(JsonObject root, String key, int fallback) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsInt();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static boolean optionalBoolean(JsonObject root, String key, boolean fallback) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsBoolean();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static String optionalString(JsonObject root, String key, String fallback) {
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsString();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    public enum AccelPitchMode {
        STANDARD,
        DATASET_LEGACY
    }

    public record Settings(
            String apiKey,
            double threshold,
            int minConsecutive,
            long combatWindowMs,
            long sequenceGapMs,
            AccelPitchMode accelPitchMode,
            boolean punish,
            boolean mitigate,
            boolean debug,
            boolean warnOpsOnFailure
    ) {

        public static Settings fromConfig(FileConfiguration config) {
            String apiKey = config.getString("aim-cloud.api-key", "");
            if (apiKey == null) {
                apiKey = "";
            }

            double threshold = config.getDouble("aim-cloud.threshold", 0.99);
            if (!Double.isFinite(threshold)) {
                threshold = 0.99;
            }
            threshold = Math.max(0.0, Math.min(1.0, threshold));

            int minConsecutive = Math.max(1, config.getInt("aim-cloud.min-consecutive", 1));

            long combatWindowMs = Math.max(0L, config.getLong("aim-cloud.combat-window-ms", 4000L));
            long sequenceGapMs = Math.max(1L, config.getLong("aim-cloud.sequence-gap-ms", 1000L));

            String rawMode = config.getString("aim-cloud.accel-pitch-mode", "standard");
            AccelPitchMode accelPitchMode = "dataset-legacy".equalsIgnoreCase(rawMode)
                    ? AccelPitchMode.DATASET_LEGACY
                    : AccelPitchMode.STANDARD;

            return new Settings(
                    apiKey.trim(),
                    threshold,
                    minConsecutive,
                    combatWindowMs,
                    sequenceGapMs,
                    accelPitchMode,
                    config.getBoolean("aim-cloud.punish", true),
                    config.getBoolean("aim-cloud.mitigate", false),
                    config.getBoolean("aim-cloud.debug", true),
                    config.getBoolean("aim-cloud.warn-ops-on-failure", true)
            );
        }

        public boolean hasApiKey() {
            return !apiKey.isBlank() && !"mcac_your_key".equalsIgnoreCase(apiKey);
        }
    }

    public record Rotation(float deltaYaw, float deltaPitch, float accelYaw, float accelPitch) {
    }

    public record Prediction(
            double probability,
            double minWindowProbability,
            double maxWindowProbability,
            double stdDev,
            int windowCount,
            boolean isCheater,
            String label,
            double confidence,
            double threshold,
            List<Double> windowProbabilities
    ) {
    }
}
