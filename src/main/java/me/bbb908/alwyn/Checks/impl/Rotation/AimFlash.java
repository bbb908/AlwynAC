package me.bbb908.alwyn.Checks.impl.Rotation;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Engines.AimCloudClient;
import me.bbb908.alwyn.Engines.AimFlashFeatures;
import me.bbb908.alwyn.Engines.AimFlashModel;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Local (no HTTP) aim check running the compact "flash" model from resources.
 * Model: 10-rotation windows, 127 rotation features, class-weighted towards
 * a very low false-positive rate on legitimate players.
 */
public class AimFlash extends Check {

    private static final long MITIGATION_MS = 5000L;
    private static final int MAX_BUFFERED_WINDOWS = 4;

    private static volatile AimFlashModel sharedModel;

    private final AimFlashModel model;
    private final ArrayDeque<AimCloudClient.Rotation> samples = new ArrayDeque<>();
    private final AtomicInteger consecutiveHigh = new AtomicInteger();

    private volatile Settings settings;

    private float lastYaw;
    private float lastPitch;
    private float lastDeltaYaw;
    private float lastDeltaPitch;
    private boolean hasLastRotation;
    private long lastRotationAt;
    private volatile long lastAttackAt;

    public AimFlash() {
        super("Flash", "ML", CheckType.Rotation, 5, CheckStatus.Mitigation);
        this.model = loadSharedModel();
        this.settings = Settings.fromConfig(Alwyn.instance.getConfig());
    }

    @Override
    public boolean isBedrockExempt() {
        return true;
    }

    private static AimFlashModel loadSharedModel() {
        AimFlashModel loaded = sharedModel;
        if (loaded != null) return loaded;
        synchronized (AimFlash.class) {
            if (sharedModel == null) {
                try {
                    sharedModel = AimFlashModel.loadBundled();
                } catch (RuntimeException e) {
                    if (Alwyn.instance != null) {
                        Alwyn.instance.getLogger().warning("[AimFlash] Could not load aim flash model: " + e.getMessage());
                    }
                }
            }
            return sharedModel;
        }
    }

    public void reloadSettings(FileConfiguration config) {
        this.settings = Settings.fromConfig(config);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        AimFlashModel activeModel = model;
        if (activeModel == null) {
            return;
        }

        if (PacketCategoryUtil.isAttackPacket(event)) {
            lastAttackAt = System.currentTimeMillis();
            Settings current = settings;
            List<AimCloudClient.Rotation> window = null;
            synchronized (this) {
                if (samples.size() >= activeModel.windowSize()) {
                    window = takeWindowLocked(activeModel.windowSize());
                }
            }
            if (window != null) {
                evaluate(current, window);
            }
            return;
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) {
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

        Settings current = settings;
        long now = System.currentTimeMillis();
        boolean inCombat = now - lastAttackAt <= current.combatWindowMs();
        List<AimCloudClient.Rotation> window = null;

        synchronized (this) {
            if (hasLastRotation && now - lastRotationAt > current.sequenceGapMs()) {
                resetSequenceLocked();
            }

            float deltaYaw = 0.0f;
            float deltaPitch = 0.0f;
            if (hasLastRotation) {
                deltaYaw = yaw - lastYaw;
                deltaPitch = pitch - lastPitch;
            }

            float accelYaw = lastDeltaYaw - deltaYaw;
            float accelPitch = current.accelPitchMode() == AimCloudClient.AccelPitchMode.DATASET_LEGACY
                    ? lastDeltaPitch - lastDeltaYaw
                    : lastDeltaPitch - deltaPitch;

            samples.addLast(new AimCloudClient.Rotation(deltaYaw, deltaPitch, accelYaw, accelPitch));

            lastYaw = yaw;
            lastPitch = pitch;
            lastDeltaYaw = deltaYaw;
            lastDeltaPitch = deltaPitch;
            hasLastRotation = true;
            lastRotationAt = now;

            if (!inCombat) {
                consecutiveHigh.set(0);
                while (samples.size() > activeModel.windowSize()) {
                    samples.removeFirst();
                }
                return;
            }

            if (samples.size() > activeModel.windowSize() * MAX_BUFFERED_WINDOWS) {
                resetSequenceLocked();
                return;
            }

            if (samples.size() >= activeModel.windowSize()) {
                window = takeWindowLocked(activeModel.windowSize());
            }
        }

        if (window != null) {
            evaluate(current, window);
        }
    }

    private List<AimCloudClient.Rotation> takeWindowLocked(int windowSize) {
        List<AimCloudClient.Rotation> window = new ArrayList<>(windowSize);
        for (int i = 0; i < windowSize; i++) {
            window.add(samples.removeFirst());
        }
        return window;
    }

    private void evaluate(Settings current, List<AimCloudClient.Rotation> window) {
        int n = window.size();
        float[] deltaYaw = new float[n];
        float[] deltaPitch = new float[n];
        float[] accelYaw = new float[n];
        float[] accelPitch = new float[n];
        for (int i = 0; i < n; i++) {
            AimCloudClient.Rotation rotation = window.get(i);
            deltaYaw[i] = rotation.deltaYaw();
            deltaPitch[i] = rotation.deltaPitch();
            accelYaw[i] = rotation.accelYaw();
            accelPitch[i] = rotation.accelPitch();
        }

        double probability;
        try {
            double[] features = AimFlashFeatures.extract(deltaYaw, deltaPitch, accelYaw, accelPitch);
            probability = model.predictProbability(features);
        } catch (RuntimeException e) {
            if (current.debug() && Alwyn.instance != null) {
                Alwyn.instance.getLogger().warning("[AimFlash] prediction failed: " + e.getMessage());
            }
            return;
        }

        boolean high = probability >= current.threshold();
        int streak = high ? consecutiveHigh.incrementAndGet() : 0;
        if (!high) {
            consecutiveHigh.set(0);
        }

        Player player = getProfile() == null ? null : getProfile().getPlayer();
        String playerName = player == null ? "unknown" : player.getName();
        String info = String.format(Locale.ROOT,
                "probability=%.5f threshold=%.3f windows=%d streak=%d/%d",
                probability, current.threshold(), n, streak, current.minConsecutive());

        if (current.debug() && Alwyn.instance != null) {
            Alwyn.instance.getLogger().info("[AimFlash] " + playerName + " " + info);
        }

        if (!high || streak < current.minConsecutive()) {
            return;
        }

        consecutiveHigh.set(0);

        if (Bukkit.isPrimaryThread()) {
            handleFlag(current, info);
            return;
        }
        try {
            Bukkit.getScheduler().runTask(Alwyn.instance, () -> handleFlag(current, info));
        } catch (RuntimeException e) {
            if (current.debug() && Alwyn.instance != null) {
                Alwyn.instance.getLogger().warning("[AimFlash] could not schedule flag: " + e.getMessage());
            }
        }
    }

    private void handleFlag(Settings current, String info) {
        if (!enabled) {
            return;
        }
        Player player = getProfile() == null ? null : getProfile().getPlayer();
        if (player == null || !player.isOnline()) {
            return;
        }
        if (!current.punish()) {
            Alwyn.instance.getLogger().warning("[AimFlash] " + player.getName()
                    + " would flag (punish=false): " + info);
            return;
        }
        if (current.mitigate()) {
            mitigateAttack(95.0, MITIGATION_MS);
        }
        flag("ML " + info);
    }

    private void resetSequenceLocked() {
        samples.clear();
        hasLastRotation = false;
        lastYaw = 0.0f;
        lastPitch = 0.0f;
        lastDeltaYaw = 0.0f;
        lastDeltaPitch = 0.0f;
        lastRotationAt = 0L;
        consecutiveHigh.set(0);
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        synchronized (this) {
            resetSequenceLocked();
            lastAttackAt = 0L;
        }
    }

    public record Settings(
            double threshold,
            int minConsecutive,
            long combatWindowMs,
            long sequenceGapMs,
            AimCloudClient.AccelPitchMode accelPitchMode,
            boolean punish,
            boolean mitigate,
            boolean debug
    ) {
        public static Settings fromConfig(FileConfiguration config) {
            double threshold = config.getDouble("aim-flash.threshold", 0.99);
            if (!Double.isFinite(threshold)) {
                threshold = 0.99;
            }
            threshold = Math.max(0.0, Math.min(1.0, threshold));

            int minConsecutive = Math.max(1, config.getInt("aim-flash.min-consecutive", 2));
            long combatWindowMs = Math.max(0L, config.getLong("aim-flash.combat-window-ms", 4000L));
            long sequenceGapMs = Math.max(1L, config.getLong("aim-flash.sequence-gap-ms", 1000L));

            String rawMode = config.getString("aim-flash.accel-pitch-mode", "standard");
            AimCloudClient.AccelPitchMode accelPitchMode = "dataset-legacy".equalsIgnoreCase(rawMode)
                    ? AimCloudClient.AccelPitchMode.DATASET_LEGACY
                    : AimCloudClient.AccelPitchMode.STANDARD;

            return new Settings(
                    threshold,
                    minConsecutive,
                    combatWindowMs,
                    sequenceGapMs,
                    accelPitchMode,
                    config.getBoolean("aim-flash.punish", true),
                    config.getBoolean("aim-flash.mitigate", false),
                    config.getBoolean("aim-flash.debug", false)
            );
        }
    }
}
