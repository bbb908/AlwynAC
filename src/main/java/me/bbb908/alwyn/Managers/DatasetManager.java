package me.bbb908.alwyn.Managers;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Engines.AimCloudClient;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Collects rotation windows into a CSV dataset for training the aim detector.
 *
 * <p>A window is 30 consecutive rotation samples that all have
 * {@code new_sequence = false}, meaning the window never crosses a sequence
 * reset/gap. Completed windows are appended to {@code plugins/Alwyn/legit.csv}
 * for {@code legit} data and {@code plugins/Alwyn/cheater.csv} for
 * {@code cheat} data.</p>
 */
public final class DatasetManager {

    public static final int WINDOW_SIZE = AimCloudClient.WINDOW_SIZE;
    public static final String LEGIT_FILE_NAME = "legit.csv";
    public static final String CHEATER_FILE_NAME = "cheater.csv";
    public static final String HEADER =
            "uuid,yaw,pitch,delta_yaw,delta_pitch,accel_yaw,accel_pitch,time,new_sequence";

    private static final String PREFIX = "§cAlwyn §0» §7";
    private static final long DEFAULT_SEQUENCE_GAP_MS = 1000L;

    private final Object fileLock = new Object();
    private final Object sessionLock = new Object();

    private GatherSession activeSession;

    public boolean isGathering() {
        synchronized (sessionLock) {
            return activeSession != null;
        }
    }

    /**
     * Starts a new gather session.
     *
     * @param sender            who receives progress/error messages
     * @param targets           online players whose rotations should be sampled
     * @param targetDescription display name of the target selection ("*" or player name)
     * @param windowCount       total number of complete windows to collect
     * @param label             "legit" or "cheat"
     * @return true when the session started
     */
    public boolean startGather(
            CommandSender sender,
            Collection<? extends Player> targets,
            String targetDescription,
            int windowCount,
            String label
    ) {
        Set<UUID> targetIds = new HashSet<>();
        for (Player player : targets) {
            if (player != null) {
                targetIds.add(player.getUniqueId());
            }
        }

        if (targetIds.isEmpty()) {
            sendMessage(sender, PREFIX + "§cNo matching online players to gather from.");
            return false;
        }

        synchronized (sessionLock) {
            if (activeSession != null) {
                sendMessage(sender, PREFIX + "§cA dataset gather is already in progress. Wait for it to finish.");
                return false;
            }

            activeSession = new GatherSession(sender, targetIds, targetDescription, windowCount, label.toLowerCase(Locale.ROOT));
        }

        sendMessage(sender, PREFIX + "§aGathering §f" + windowCount + "§a window"
                + (windowCount == 1 ? "" : "s") + " of §f" + label.toLowerCase(Locale.ROOT)
                + "§a data from §f" + targetDescription + "§a...");
        return true;
    }

    /**
     * Feeds a received rotation packet into the active gather session, if any.
     */
    public void processPacket(PacketReceiveEvent event, Profile profile) {
        if (event == null || profile == null) {
            return;
        }

        synchronized (sessionLock) {
            if (activeSession == null) {
                return;
            }
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) {
            return;
        }

        Player player = profile.getPlayer();
        if (player == null) {
            return;
        }

        float yaw;
        float pitch;
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
            WrapperPlayClientPlayerPositionAndRotation packet =
                    new WrapperPlayClientPlayerPositionAndRotation(event);
            yaw = packet.getYaw();
            pitch = packet.getPitch();
        } else if (event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION) {
            WrapperPlayClientPlayerRotation packet = new WrapperPlayClientPlayerRotation(event);
            yaw = packet.getYaw();
            pitch = packet.getPitch();
        } else {
            return;
        }

        if (!Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            return;
        }

        processRotation(player.getUniqueId(), System.currentTimeMillis(), yaw, pitch);
    }

    private void processRotation(UUID uuid, long now, float yaw, float pitch) {
        List<Sample> completedWindow = null;
        GatherSession sessionToComplete = null;
        GatherSession sessionForProgress = null;
        int completedCount = 0;
        int targetCount = 0;
        String label = null;

        synchronized (sessionLock) {
            GatherSession session = activeSession;
            if (session == null || !session.targets.contains(uuid)) {
                return;
            }

            PlayerState state = session.states.get(uuid);
            if (state == null) {
                state = new PlayerState();
                session.states.put(uuid, state);
            }

            long sequenceGapMs = getSequenceGapMs();
            boolean newSequence = !state.hasLastRotation || now - state.lastRotationAt > sequenceGapMs;

            float deltaYaw;
            float deltaPitch;
            float accelYaw;
            float accelPitch;

            if (newSequence) {
                deltaYaw = 0.0f;
                deltaPitch = 0.0f;
                accelYaw = 0.0f;
                accelPitch = 0.0f;
                state.windowBuffer.clear();
            } else {
                deltaYaw = yaw - state.lastYaw;
                deltaPitch = pitch - state.lastPitch;
                accelYaw = state.lastDeltaYaw - deltaYaw;

                AimCloudClient.Settings settings = getAimCloudSettings();
                boolean datasetLegacy = settings != null
                        && settings.accelPitchMode() == AimCloudClient.AccelPitchMode.DATASET_LEGACY;
                accelPitch = datasetLegacy
                        ? state.lastDeltaPitch - state.lastDeltaYaw
                        : state.lastDeltaPitch - deltaPitch;
            }

            state.hasLastRotation = true;
            state.lastYaw = yaw;
            state.lastPitch = pitch;
            state.lastDeltaYaw = deltaYaw;
            state.lastDeltaPitch = deltaPitch;
            state.lastRotationAt = now;

            // The sample that starts a sequence has new_sequence=true, so it only
            // establishes the baseline for the following samples.
            if (newSequence) {
                return;
            }

            state.windowBuffer.add(new Sample(
                    uuid,
                    yaw,
                    pitch,
                    deltaYaw,
                    deltaPitch,
                    accelYaw,
                    accelPitch,
                    now,
                    false
            ));

            if (state.windowBuffer.size() >= WINDOW_SIZE) {
                completedWindow = new ArrayList<>(state.windowBuffer);
                state.windowBuffer.clear();

                session.completedWindows++;
                completedCount = session.completedWindows;
                targetCount = session.targetWindows;
                label = session.label;
                sessionForProgress = session;

                if (completedCount >= targetCount) {
                    sessionToComplete = session;
                    activeSession = null;
                }
            }
        }

        if (completedWindow == null) {
            return;
        }

        try {
            appendWindow(completedWindow, label);
        } catch (IOException e) {
            String fileName = getDatasetFileName(label);
            if (Alwyn.instance != null) {
                Alwyn.instance.getLogger().severe("[Dataset] Could not write " + fileName + ": " + e.getMessage());
            }
            synchronized (sessionLock) {
                if (activeSession == sessionForProgress) {
                    activeSession = null;
                }
            }
            if (sessionForProgress != null) {
                sendMessage(sessionForProgress.sender, PREFIX + "§cDataset gather failed while writing "
                        + fileName + ": " + e.getMessage());
            }
            return;
        }

        if (sessionToComplete != null) {
            sendMessage(sessionToComplete.sender, PREFIX + "§aDataset gather complete: collected §f"
                    + completedCount + "§a window" + (completedCount == 1 ? "" : "s") + " (§f"
                    + (completedCount * WINDOW_SIZE) + "§a rows) of §f" + label
                    + "§a data from §f" + sessionToComplete.targetDescription
                    + "§a and saved to §f" + getDatasetFile(label).getPath());
        } else if (sessionForProgress != null && shouldSendProgress(completedCount, targetCount)) {
            sendMessage(sessionForProgress.sender, PREFIX + "§7Collected §f" + completedCount + "/"
                    + targetCount + "§7 " + label + " window(s) from §f"
                    + sessionForProgress.targetDescription + "§7.");
        }
    }

    private static boolean shouldSendProgress(int completed, int target) {
        if (target <= 10) {
            return true;
        }
        int step = Math.max(1, target / 10);
        return completed == target || completed % step == 0;
    }

    public void onPlayerQuit(Player player) {
        if (player == null) {
            return;
        }

        UUID uuid = player.getUniqueId();
        CommandSender sender = null;
        String message = null;

        synchronized (sessionLock) {
            GatherSession session = activeSession;
            if (session == null || !session.targets.contains(uuid)) {
                return;
            }

            session.targets.remove(uuid);
            session.states.remove(uuid);

            if (session.targets.isEmpty()) {
                activeSession = null;
                sender = session.sender;
                message = PREFIX + "§cDataset gather cancelled: all target players disconnected.";
            }
        }

        if (sender != null) {
            sendMessage(sender, message);
        }
    }

    public void shutdown() {
        synchronized (sessionLock) {
            activeSession = null;
        }
    }

    public static String getDatasetFileName(String label) {
        return "cheat".equalsIgnoreCase(label) ? CHEATER_FILE_NAME : LEGIT_FILE_NAME;
    }

    public File getDatasetFile(String label) {
        File folder = Alwyn.instance == null ? new File("plugins/Alwyn") : Alwyn.instance.getDataFolder();
        return new File(folder, getDatasetFileName(label));
    }

    private void appendWindow(List<Sample> window, String label) throws IOException {
        File datasetFile = getDatasetFile(label);
        File parent = datasetFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Could not create plugin data folder " + parent.getPath());
        }

        Path path = datasetFile.toPath();
        synchronized (fileLock) {
            StringBuilder builder = new StringBuilder();
            boolean writeHeader = !Files.exists(path) || Files.size(path) == 0L;
            if (writeHeader) {
                builder.append(HEADER).append('\n');
            }

            for (Sample sample : window) {
                builder.append(sample.uuid).append(',')
                        .append(sample.yaw).append(',')
                        .append(sample.pitch).append(',')
                        .append(sample.deltaYaw).append(',')
                        .append(sample.deltaPitch).append(',')
                        .append(sample.accelYaw).append(',')
                        .append(sample.accelPitch).append(',')
                        .append(sample.time).append(',')
                        .append(sample.newSequence ? "true" : "false").append('\n');
            }

            Files.writeString(
                    path,
                    builder.toString(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND
            );
        }
    }

    private static AimCloudClient.Settings getAimCloudSettings() {
        if (Alwyn.instance == null || Alwyn.instance.aimCloudClient == null) {
            return null;
        }
        return Alwyn.instance.aimCloudClient.getSettings();
    }

    private static long getSequenceGapMs() {
        AimCloudClient.Settings settings = getAimCloudSettings();
        if (settings == null) {
            return DEFAULT_SEQUENCE_GAP_MS;
        }
        return Math.max(1L, settings.sequenceGapMs());
    }

    private static void sendMessage(CommandSender sender, String message) {
        if (sender == null || message == null) {
            return;
        }

        if (Bukkit.isPrimaryThread()) {
            try {
                sender.sendMessage(message);
            } catch (RuntimeException ignored) {
                // The sender is gone; nothing else to do.
            }
            return;
        }

        try {
            Bukkit.getScheduler().runTask(Alwyn.instance, () -> {
                try {
                    sender.sendMessage(message);
                } catch (RuntimeException ignored) {
                    // The sender is gone; nothing else to do.
                }
            });
        } catch (RuntimeException e) {
            try {
                sender.sendMessage(message);
            } catch (RuntimeException ignored) {
                // The sender is gone; nothing else to do.
            }
        }
    }

    private static final class GatherSession {
        private final CommandSender sender;
        private final Set<UUID> targets;
        private final String targetDescription;
        private final int targetWindows;
        private final String label;
        private final Map<UUID, PlayerState> states = new HashMap<>();
        private int completedWindows;

        private GatherSession(
                CommandSender sender,
                Set<UUID> targets,
                String targetDescription,
                int targetWindows,
                String label
        ) {
            this.sender = sender;
            this.targets = targets;
            this.targetDescription = targetDescription;
            this.targetWindows = targetWindows;
            this.label = label;
        }
    }

    private static final class PlayerState {
        private boolean hasLastRotation;
        private float lastYaw;
        private float lastPitch;
        private float lastDeltaYaw;
        private float lastDeltaPitch;
        private long lastRotationAt;
        private final List<Sample> windowBuffer = new ArrayList<>(WINDOW_SIZE);
    }

    private record Sample(
            UUID uuid,
            float yaw,
            float pitch,
            float deltaYaw,
            float deltaPitch,
            float accelYaw,
            float accelPitch,
            long time,
            boolean newSequence
    ) {
    }
}
