package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;

import java.util.ArrayDeque;
import java.util.Deque;

public class ScaffoldKinematics extends Check {

    private float lastDeltaYaw = 0.0f;
    private float lastAccelYaw = 0.0f;

    private float lastDeltaPitch = 0.0f;
    private float lastAccelPitch = 0.0f;

    private int linearStreak = 0;
    private long lastPlacementTimestamp = 0L;
    private boolean placedThisTick = false;

    private final Deque<KinematicSample> jerkWindow = new ArrayDeque<>(20);

    public ScaffoldKinematics() {
        super("Scaffold", "Kinematics", CheckType.Scaffold, 3, CheckStatus.Active);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);

            if (packet.getBlockPosition().getY() != -1) {
                lastPlacementTimestamp = System.currentTimeMillis();
                placedThisTick = true;
            }
            return;
        }

        boolean isPosRot = event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;
        boolean isRot = event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION;

        if (!isPosRot && !isRot) return;

        float currentYaw;
        float currentPitch;

        if (isPosRot) {
            WrapperPlayClientPlayerPositionAndRotation wrap = new WrapperPlayClientPlayerPositionAndRotation(event);
            currentYaw = wrap.getYaw();
            currentPitch = wrap.getPitch();
        } else {
            WrapperPlayClientPlayerRotation wrap = new WrapperPlayClientPlayerRotation(event);
            currentYaw = wrap.getYaw();
            currentPitch = wrap.getPitch();
        }

        RotationPacker packer = getProfile().getRotationPacker();
        if (packer.lastRotation == null) return;

        boolean isScaffoldingContext = (System.currentTimeMillis() - lastPlacementTimestamp) < 1500L;

        float deltaYaw = Math.abs(RotationPacker.wrapAngleTo180(currentYaw - packer.lastYaw));
        float deltaPitch = Math.abs(currentPitch - packer.lastPitch);

        float accelYaw = deltaYaw - lastDeltaYaw;
        float accelPitch = deltaPitch - lastDeltaPitch;

        float jerkYaw = Math.abs(accelYaw - lastAccelYaw);
        float jerkPitch = Math.abs(accelPitch - lastAccelPitch);

        if (isScaffoldingContext) {
            handleSnapToStop(deltaYaw, lastDeltaYaw, deltaPitch, lastDeltaPitch);
            handleLinearInterpolation(deltaYaw, accelYaw, deltaPitch, accelPitch);
            handleJerkSmoothness(deltaYaw, deltaPitch, jerkYaw, jerkPitch);
        }

        this.lastDeltaYaw = deltaYaw;
        this.lastAccelYaw = accelYaw;
        this.lastDeltaPitch = deltaPitch;
        this.lastAccelPitch = accelPitch;
        this.placedThisTick = false;
    }

    private void handleSnapToStop(float dYaw, float lastDYaw, float dPitch, float lastDPitch) {
        if (!placedThisTick) return;

        boolean yawSnapped = lastDYaw > 14.0f && dYaw <= 0.0001f;
        boolean pitchSnapped = lastDPitch > 10.0f && dPitch <= 0.0001f;

        if (yawSnapped || pitchSnapped) {
            if (increaseBuffer(1.5) >= 3.0) {
                flag(String.format("Snap-Stop (lastDY=%.1f->dY=%.3f, lastDP=%.1f->dP=%.3f)", 
                        lastDYaw, dYaw, lastDPitch, dPitch));
                setback();
            }
        } else {
            decreaseBuffer(0.1);
        }
    }

    private void handleLinearInterpolation(float dYaw, float aYaw, float dPitch, float aPitch) {
        boolean linearYaw = dYaw > 1.5f && Math.abs(aYaw) < 0.005f;
        boolean linearPitch = dPitch > 1.0f && Math.abs(aPitch) < 0.005f;

        if (linearYaw || linearPitch) {
            linearStreak++;
            if (linearStreak >= 4) {
                if (increaseBuffer(1.25) >= 2.5) {
                    flag(String.format("Linear curve (streak=%d, dY=%.2f, aY=%.4f)", linearStreak, dYaw, aYaw));
                    setback();
                }
            }
        } else {
            linearStreak = Math.max(0, linearStreak - 1);
        }
    }

    private void handleJerkSmoothness(float dYaw, float dPitch, float jYaw, float jPitch) {
        if (dYaw > 1.0f || dPitch > 1.0f) {
            jerkWindow.addLast(new KinematicSample(dYaw, dPitch, jYaw, jPitch));
        }

        if (jerkWindow.size() >= 16) {
            double totalDistanceYaw = 0.0;
            double totalDistancePitch = 0.0;

            for (KinematicSample s : jerkWindow) {
                totalDistanceYaw += s.deltaYaw;
                totalDistancePitch += s.deltaPitch;
            }

            double stdJerkYaw = computeStdDev(jerkWindow, s -> (double) s.jerkYaw);
            double stdJerkPitch = computeStdDev(jerkWindow, s -> (double) s.jerkPitch);

            if (totalDistanceYaw > 45.0 && stdJerkYaw < 0.075) {
                if (increaseBuffer(1.0) >= 3.0) {
                    flag(String.format("Algorithmic Yaw Curve (dist=%.1f, stdJerk=%.4f)", 
                            totalDistanceYaw, stdJerkYaw));
                    mitigateBlockPlacement(2000);
                }
            } else if (totalDistancePitch > 30.0 && stdJerkPitch < 0.05) {
                if (increaseBuffer(1.0) >= 3.0) {
                    flag(String.format("Algorithmic Pitch Curve (dist=%.1f, stdJerk=%.4f)", 
                            totalDistancePitch, stdJerkPitch));
                    mitigateBlockPlacement(2000);
                }
            } else {
                decreaseBuffer(0.15);
            }

            for (int i = 0; i < 4; i++) {
                jerkWindow.pollFirst();
            }
        }
    }

    private double computeStdDev(Iterable<KinematicSample> samples, ToDoubleFunction<KinematicSample> mapper) {
        double sum = 0.0;
        int count = 0;
        for (KinematicSample sample : samples) {
            sum += mapper.applyAsDouble(sample);
            count++;
        }
        if (count <= 1) return 0.0;

        double mean = sum / count;
        double varianceSum = 0.0;
        for (KinematicSample sample : samples) {
            double diff = mapper.applyAsDouble(sample) - mean;
            varianceSum += diff * diff;
        }
        return Math.sqrt(varianceSum / count);
    }

    @FunctionalInterface
    private interface ToDoubleFunction<T> {
        double applyAsDouble(T val);
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lastDeltaYaw = 0.0f;
        lastAccelYaw = 0.0f;
        lastDeltaPitch = 0.0f;
        lastAccelPitch = 0.0f;
        linearStreak = 0;
        lastPlacementTimestamp = 0L;
        placedThisTick = false;
        jerkWindow.clear();
    }

    private record KinematicSample(float deltaYaw, float deltaPitch, float jerkYaw, float jerkPitch) {}
}