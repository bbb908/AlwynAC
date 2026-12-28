package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;

import java.util.ArrayList;
import java.util.List;

public class HeuristicN extends Check {

    public HeuristicN() {
        super("Aim", "N", CheckType.Heuristic, 10, CheckStatus.Experimental);
    }

    private float lastYaw = Float.NaN;
    private float lastPitch = Float.NaN;
    private float lastDeltaYaw = 0.0F;
    private float lastDeltaPitch = 0.0F;

    private long lastClickTimeMs = 0L;
    private long lastAttackTimeMs = 0L;

    private static final long ACTIVE_CLICK_WINDOW_MS = 250L;
    private static final long IDLE_MIN_DELAY_MS = 450L;
    private static final long IDLE_MAX_DELAY_MS = 3000L;
    private static final long COMBAT_RECENCY_MS = 7000L;

    private static final int REQUIRED_SAMPLES = 40;
    private final List<Double> idleAccelerations = new ArrayList<>();
    private final List<Double> activeAccelerations = new ArrayList<>();

    private static final double[] BUCKET_EDGES = {0.75D, 1.75D, 3.25D, 5.5D, 9.0D, 14.0D, 22.0D};
    private static final int NUM_BUCKETS = 8;

    private RotationPacker aimHandler = null;
    private MovementPacker movementHandler = null;

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (aimHandler == null) aimHandler = getProfile().getRotationPacker();
        if (movementHandler == null) movementHandler = getProfile().getMovementPacker();

        long now = System.currentTimeMillis();

        if (event.getPacketType() == PacketType.Play.Client.ANIMATION) {
            lastClickTimeMs = now;
            return;
        }

        if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
            if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
                lastClickTimeMs = now;
                lastAttackTimeMs = now;
            }
            return;
        }

        boolean isRot = event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION;
        boolean isPosRot = event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;

        if (!isRot && !isPosRot) return;

        float yaw;
        float pitch;

        if (isRot) {
            WrapperPlayClientPlayerRotation p = new WrapperPlayClientPlayerRotation(event);
            yaw = p.getYaw();
            pitch = p.getPitch();
        } else {
            WrapperPlayClientPlayerPositionAndRotation p = new WrapperPlayClientPlayerPositionAndRotation(event);
            yaw = p.getYaw();
            pitch = p.getPitch();
        }

        if (Float.isNaN(lastYaw) || Float.isNaN(lastPitch)) {
            lastYaw = yaw;
            lastPitch = pitch;
            return;
        }

        float dYaw = wrapDegrees(yaw - lastYaw);
        float dPitch = pitch - lastPitch;

        double speed = Math.hypot(dYaw, dPitch);

        float accelYaw = dYaw - lastDeltaYaw;
        float accelPitch = dPitch - lastDeltaPitch;
        double accel = Math.hypot(accelYaw, accelPitch);

        boolean pitchClamped = Math.abs(pitch) >= 89.0F || Math.abs(lastPitch) >= 89.0F;
        boolean recentCombat = (now - lastAttackTimeMs) <= COMBAT_RECENCY_MS;
        boolean validVelocity = speed >= 1.0D && speed <= 35.0D;

        if (recentCombat && !pitchClamped && validVelocity) {
            long timeSinceClick = now - lastClickTimeMs;

            if (timeSinceClick <= ACTIVE_CLICK_WINDOW_MS) {
                if (activeAccelerations.size() < REQUIRED_SAMPLES) {
                    activeAccelerations.add(accel);
                }
            } else if (timeSinceClick >= IDLE_MIN_DELAY_MS && timeSinceClick <= IDLE_MAX_DELAY_MS) {
                if (idleAccelerations.size() < REQUIRED_SAMPLES) {
                    idleAccelerations.add(accel);
                }
            }

            if (activeAccelerations.size() >= REQUIRED_SAMPLES && idleAccelerations.size() >= REQUIRED_SAMPLES) {
                evaluateClickDivergence();
                activeAccelerations.clear();
                idleAccelerations.clear();
            }
        }

        lastDeltaYaw = dYaw;
        lastDeltaPitch = dPitch;
        lastYaw = yaw;
        lastPitch = pitch;
    }

    private void evaluateClickDivergence() {
        double[] pIdle = computeProbabilityMass(idleAccelerations);
        double[] pActive = computeProbabilityMass(activeAccelerations);

        double klIdleActive = computeKLDivergence(pIdle, pActive);
        double klActiveIdle = computeKLDivergence(pActive, pIdle);
        double symmetricKL = (klIdleActive + klActiveIdle) / 2.0D;

        double varIdle = computeVariance(idleAccelerations);
        double varActive = computeVariance(activeAccelerations);

        double varianceRatio = (varActive > 1e-4D) ? (varIdle / varActive) : (varIdle / 1e-4D);

        boolean isExtremeShift = symmetricKL > 3.0D && varianceRatio > 5.0D;
        boolean isArtificialFreeze = symmetricKL > 2.3D && varActive < 0.08D && varIdle > 0.8D;

        if (isExtremeShift || isArtificialFreeze) {
            increaseBuffer(1.0D);

            if (getBuffer() > 3.0D) {
                flag(String.format("kl=%.2f, vRatio=%.1f, varAct=%.3f, varIdle=%.3f, buf=%.1f",
                        symmetricKL, varianceRatio, varActive, varIdle, getBuffer()));
            }
        } else {
            decreaseBuffer(0.25D);
        }
    }

    private double[] computeProbabilityMass(List<Double> samples) {
        int[] counts = new int[NUM_BUCKETS];

        for (double val : samples) {
            int bucket = getBucketIndex(val);
            counts[bucket]++;
        }

        double[] pmf = new double[NUM_BUCKETS];
        int total = samples.size();

        for (int i = 0; i < NUM_BUCKETS; i++) {
            pmf[i] = (counts[i] + 1.0D) / (total + NUM_BUCKETS);
        }

        return pmf;
    }

    private int getBucketIndex(double value) {
        for (int i = 0; i < BUCKET_EDGES.length; i++) {
            if (value < BUCKET_EDGES[i]) return i;
        }
        return NUM_BUCKETS - 1;
    }

    private double computeKLDivergence(double[] p, double[] q) {
        double divergence = 0.0D;
        for (int i = 0; i < p.length; i++) {
            if (p[i] > 0.0D && q[i] > 0.0D) {
                divergence += p[i] * (Math.log(p[i] / q[i]) / Math.log(2.0D));
            }
        }
        return Math.max(0.0D, divergence);
    }

    private double computeVariance(List<Double> list) {
        int n = list.size();
        if (n <= 1) return 0.0D;

        double sum = 0.0D;
        for (double val : list) sum += val;
        double mean = sum / n;

        double sumSq = 0.0D;
        for (double val : list) {
            double diff = val - mean;
            sumSq += diff * diff;
        }

        return sumSq / (n - 1);
    }

    private float wrapDegrees(float angle) {
        angle %= 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lastYaw = Float.NaN;
        lastPitch = Float.NaN;
        lastDeltaYaw = 0.0f;
        lastDeltaPitch = 0.0f;
        lastClickTimeMs = 0L;
        lastAttackTimeMs = 0L;
        idleAccelerations.clear();
        activeAccelerations.clear();
        aimHandler = null;
        movementHandler = null;
    }
}