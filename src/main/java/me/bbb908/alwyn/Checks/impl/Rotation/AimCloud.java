package me.bbb908.alwyn.Checks.impl.Rotation;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Engines.AimCloudClient;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Cloud - sends rotation windows to the mcaimcloud detector and turns its
 * averaged cheat probability into a violation.
 *
 * <p>Rotations are buffered continuously per sequence so an attack can be
 * evaluated immediately using the aim leading up to the hit. While in combat
 * (within combat-window-ms of an attack), each batch of three complete
 * 30-rotation windows is sent. Every request contains exactly three complete
 * 30-rotation windows from the same rotation sequence. A configurable number
 * of consecutive high-probability responses can be required before flagging.</p>
 */
public class AimCloud extends Check {

    private static final int WINDOW_SIZE = AimCloudClient.WINDOW_SIZE;
    private static final int WINDOWS_PER_REQUEST = AimCloudClient.WINDOWS_PER_REQUEST;
    private static final int SAMPLES_PER_REQUEST = WINDOW_SIZE * WINDOWS_PER_REQUEST;

    private static final int MAX_IN_FLIGHT = 2;
    private static final int MAX_BUFFERED_SAMPLES = SAMPLES_PER_REQUEST * 2;
    private static final long MITIGATION_MS = 1000L;

    private final ArrayDeque<AimCloudClient.Rotation> samples = new ArrayDeque<>();
    private final AtomicInteger inFlight = new AtomicInteger();
    private final AtomicInteger consecutiveHigh = new AtomicInteger();
    private final AtomicLong sequenceId = new AtomicLong();

    private float lastYaw;
    private float lastPitch;
    private float lastDeltaYaw;
    private float lastDeltaPitch;
    private boolean hasLastRotation;
    private long lastRotationAt;

    private volatile long lastAttackAt;
    private volatile long mitigateUntil;

    public AimCloud() {
        super("Cloud", "ML", CheckType.Rotation, 5, CheckStatus.Active);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (PacketCategoryUtil.isAttackPacket(event)) {
            long now = System.currentTimeMillis();
            long previousAttackAt = lastAttackAt;
            lastAttackAt = now;
            if (now < mitigateUntil) {
                event.setCancelled(true);
            }
            handleAttack(now, previousAttackAt);
            return;
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) {
            return;
        }

        AimCloudClient client = Alwyn.instance.aimCloudClient;
        if (client == null) {
            return;
        }

        AimCloudClient.Settings settings = client.getSettings();
        if (!client.canSend()) {
            client.notifyFailure("No API key configured (aim-cloud.api-key).");
            synchronized (this) {
                if (!samples.isEmpty() || hasLastRotation) {
                    resetSequenceLocked();
                }
            }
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

        long now = System.currentTimeMillis();
        boolean inCombat = now - lastAttackAt <= settings.combatWindowMs();
        Batch batch = null;

        synchronized (this) {
            if (hasLastRotation && now - lastRotationAt > settings.sequenceGapMs()) {
                resetSequenceLocked();
            }

            float deltaYaw = 0.0f;
            float deltaPitch = 0.0f;
            if (!hasLastRotation) {
                sequenceId.incrementAndGet();
            } else {
                deltaYaw = yaw - lastYaw;
                deltaPitch = pitch - lastPitch;
            }

            float accelYaw = lastDeltaYaw - deltaYaw;
            float accelPitch = settings.accelPitchMode() == AimCloudClient.AccelPitchMode.DATASET_LEGACY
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
                // Keep the most recent full request worth of rotations so the
                // next hit can be evaluated immediately using the aim leading
                // up to it. No requests are sent outside combat.
                consecutiveHigh.set(0);
                while (samples.size() > SAMPLES_PER_REQUEST) {
                    samples.removeFirst();
                }
                return;
            }

            if (samples.size() > MAX_BUFFERED_SAMPLES) {
                // The API is too slow to keep up. Drop the backlog and start a
                // fresh sequence rather than sending windows with a gap inside.
                resetSequenceLocked();
                return;
            }

            if (samples.size() >= SAMPLES_PER_REQUEST && inFlight.get() < MAX_IN_FLIGHT) {
                batch = takeBatchLocked();
            }
        }

        if (batch != null) {
            send(settings, batch);
        }
    }

    private void handleAttack(long now, long previousAttackAt) {
        AimCloudClient client = Alwyn.instance.aimCloudClient;
        if (client == null) {
            return;
        }

        AimCloudClient.Settings settings = client.getSettings();
        if (!client.canSend()) {
            client.notifyFailure("No API key configured (aim-cloud.api-key).");
            return;
        }

        boolean newCombat = now - previousAttackAt > settings.combatWindowMs();
        Batch batch = null;
        int buffered = 0;

        synchronized (this) {
            if (newCombat) {
                // A fresh fight starts a fresh streak and invalidates responses
                // from the previous fight.
                consecutiveHigh.set(0);
                sequenceId.incrementAndGet();
            }

            if (hasLastRotation && now - lastRotationAt > settings.sequenceGapMs()) {
                resetSequenceLocked();
            }

            buffered = samples.size();

            if (samples.size() >= SAMPLES_PER_REQUEST && inFlight.get() < MAX_IN_FLIGHT) {
                batch = takeBatchLocked();
            }
        }

        if (newCombat && settings.debug()) {
            Alwyn.instance.getLogger().info("[AimCloud] " + getProfile().getPlayer().getName()
                    + " combat started with " + buffered + " buffered rotations.");
        }

        if (batch != null) {
            send(settings, batch);
        }
    }

    private Batch takeBatchLocked() {
        List<List<AimCloudClient.Rotation>> windows = new ArrayList<>(WINDOWS_PER_REQUEST);

        for (int i = 0; i < WINDOWS_PER_REQUEST; i++) {
            List<AimCloudClient.Rotation> window = new ArrayList<>(WINDOW_SIZE);
            for (int j = 0; j < WINDOW_SIZE; j++) {
                window.add(samples.removeFirst());
            }
            windows.add(window);
        }

        inFlight.incrementAndGet();
        return new Batch(windows, sequenceId.get());
    }

    private void send(AimCloudClient.Settings settings, Batch batch) {
        AimCloudClient client = Alwyn.instance.aimCloudClient;
        if (client == null) {
            inFlight.decrementAndGet();
            return;
        }

        if (settings.debug()) {
            Alwyn.instance.getLogger().info("[AimCloud] " + getProfile().getPlayer().getName()
                    + " sending " + batch.windows().size() + " rotation windows.");
        }

        try {
            client.predict(batch.windows()).whenComplete((prediction, throwable) -> {
                try {
                    Bukkit.getScheduler().runTask(Alwyn.instance,
                            () -> handleResult(settings, batch, prediction, throwable));
                } catch (RuntimeException e) {
                    inFlight.decrementAndGet();
                }
            });
        } catch (RuntimeException e) {
            inFlight.decrementAndGet();
            if (settings.debug()) {
                Alwyn.instance.getLogger().warning("[AimCloud] could not send request: " + e.getMessage());
            }
        }
    }

    private void handleResult(
            AimCloudClient.Settings settings,
            Batch batch,
            AimCloudClient.Prediction prediction,
            Throwable throwable
    ) {
        inFlight.decrementAndGet();

        AimCloudClient client = Alwyn.instance.aimCloudClient;
        Throwable cause = throwable == null ? null : unwrap(throwable);

        if (client != null && cause != null) {
            client.notifyFailure(cause.getMessage() == null
                    ? cause.getClass().getSimpleName()
                    : cause.getMessage());
        }

        if (!enabled) {
            return;
        }

        Player player = getProfile().getPlayer();
        if (!player.isOnline()) {
            return;
        }

        if (client == null) {
            return;
        }

        if (cause != null) {
            if (settings.debug()) {
                Alwyn.instance.getLogger().warning("[AimCloud] " + player.getName()
                        + " request failed: " + (cause.getMessage() == null
                        ? cause.getClass().getSimpleName()
                        : cause.getMessage()));
            }
            return;
        }

        if (!client.canSend()) {
            return;
        }

        if (prediction == null) {
            return;
        }

        if (batch.sequenceId() != sequenceId.get()) {
            if (settings.debug()) {
                Alwyn.instance.getLogger().info("[AimCloud] " + player.getName()
                        + " ignored a response from an older rotation sequence.");
            }
            return;
        }

        boolean high = prediction.probability() >= settings.threshold()
                && prediction.windowCount() >= WINDOWS_PER_REQUEST;
        int streak = high ? consecutiveHigh.incrementAndGet() : 0;
        if (!high) {
            consecutiveHigh.set(0);
        }

        String info = String.format(Locale.ROOT,
                "probability=%.5f min=%.5f max=%.5f sd=%.5f windows=%d threshold=%.3f streak=%d/%d",
                prediction.probability(),
                prediction.minWindowProbability(),
                prediction.maxWindowProbability(),
                prediction.stdDev(),
                prediction.windowCount(),
                settings.threshold(),
                streak,
                settings.minConsecutive());

        if (settings.debug()) {
            Alwyn.instance.getLogger().info("[AimCloud] " + player.getName() + " " + info);
        }

        if (!high || streak < settings.minConsecutive()) {
            return;
        }

        consecutiveHigh.set(0);

        if (!settings.punish()) {
            Alwyn.instance.getLogger().warning("[AimCloud] " + player.getName()
                    + " would flag (punish=false): " + info);
            return;
        }

        if (settings.mitigate()) {
            mitigateUntil = System.currentTimeMillis() + MITIGATION_MS;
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

    private static Throwable unwrap(Throwable throwable) {
        Throwable current = throwable;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private record Batch(List<List<AimCloudClient.Rotation>> windows, long sequenceId) {
    }
}
