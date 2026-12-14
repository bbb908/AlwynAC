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

public class HeuristicO extends Check {

    public HeuristicO() {
        super("Aim", "O", CheckType.Heuristic, 10, CheckStatus.Mitigation);
    }

    // Kinematic tracking
    private float lastYaw = Float.NaN;
    private float lastPitch = Float.NaN;
    private float lastDeltaPitch = 0.0F;

    // Derived Hardware GCD (Base Mickey Unit in Degrees)
    private double currentGcd = 0.0D;
    private final List<Long> gcdExpansionBuffer = new ArrayList<>();
    private static final int GCD_SAMPLE_TARGET = 15;

    // 2^24 Expansion Multiplier (Matches IEEE 754 Single-Precision Mantissa)
    private static final double EXPANSION_MULT = 16777216.0D;

    // Window batching
    private int totalSamples = 0;
    private int latticeViolations = 0;
    private double cumulativeResidueSq = 0.0D;
    private static final int BATCH_WINDOW = 25;

    // Diophantine residue tolerance (accounts for network serialization float truncation)
    private static final double RESIDUE_THRESHOLD = 0.035D;

    private RotationPacker aimHandler = null;
    private MovementPacker movementHandler = null;

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (aimHandler == null) aimHandler = getProfile().getRotationPacker();
        if (movementHandler == null) movementHandler = getProfile().getMovementPacker();

        if (getBuffer() >= 3 && event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);

            if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
                event.setCancelled(true);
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

        // Ignore pitch border collisions where Minecraft hard-clamps to [-90, 90]
        boolean pitchClamped = Math.abs(pitch) >= 89.5F || Math.abs(lastPitch) >= 89.5F;

        // 1. Dynamic GCD Extraction via Pitch Euclidean Reduction
        // Pitch is impervious to coordinate wrap jumps, making it the ideal axis for GCD tracking.
        if (!pitchClamped && Math.abs(dPitch) > 0.005F && Math.abs(dPitch) < 20.0F) {
            updateDerivedGCD(Math.abs(dPitch));
        }

        // 2. Integer Lattice Verification
        // Only evaluate if a statistically valid GCD has been calibrated and movement is substantial
        boolean hasValidGcd = currentGcd >= 0.0008D && currentGcd <= 1.5D;
        boolean significantMove = (Math.abs(dYaw) > 0.1F || Math.abs(dPitch) > 0.1F) && (Math.abs(dYaw) < 45.0F);

        if (hasValidGcd && significantMove && !pitchClamped) {
            evaluateLatticePoint(dYaw, dPitch);
        }

        lastDeltaPitch = dPitch;
        lastYaw = yaw;
        lastPitch = pitch;
    }

    /**
     * Measures the Diophantine distance of (dYaw, dPitch) from the discrete grid Z * GCD.
     */
    private void evaluateLatticePoint(float dYaw, float dPitch) {
        double mickeysYaw = Math.abs(dYaw) / currentGcd;
        double mickeysPitch = Math.abs(dPitch) / currentGcd;

        // Calculate fractional distance to nearest integer Mickey
        double residueYaw = Math.abs(mickeysYaw - Math.round(mickeysYaw));
        double residuePitch = Math.abs(mickeysPitch - Math.round(mickeysPitch));

        boolean yawViolated = (Math.abs(dYaw) > 0.1F) && (residueYaw > RESIDUE_THRESHOLD);
        boolean pitchViolated = (Math.abs(dPitch) > 0.1F) && (residuePitch > RESIDUE_THRESHOLD);

        totalSamples++;
        cumulativeResidueSq += (residueYaw * residueYaw) + (residuePitch * residuePitch);

        if (yawViolated || pitchViolated) {
            latticeViolations++;
        }

        // Evaluate batch once window size is reached
        if (totalSamples >= BATCH_WINDOW) {
            double violationRatio = (double) latticeViolations / totalSamples;
            double meanResidueSq = cumulativeResidueSq / (totalSamples * 2.0D);

            /*
             * VIOLATION THRESHOLDS:
             * On a vanilla client, floating-point residue is centered at 0.000 (meanResidueSq < 0.002).
             * A floating-point smoother distributes residues uniformly across [0, 0.5], yielding:
             *   - Violation Ratio > 70% of frames off the lattice
             *   - Mean Squared Residue > 0.035
             */
            if (violationRatio > 0.65D && meanResidueSq > 0.03D) {
                increaseBuffer(1.0D);

                if (getBuffer() > 6.0D) decreaseBuffer(1);
            } else {
                // Compliant: Rotations lie on integer lattice
                decreaseBuffer(0.2D);
            }

            // Reset batch
            totalSamples = 0;
            latticeViolations = 0;
            cumulativeResidueSq = 0.0D;
        }
    }

    /**
     * Computes the GCD using Euclidean reduction on expanded fixed-point integers.
     */
    private void updateDerivedGCD(float deltaPitch) {
        if (Math.abs(deltaPitch - lastDeltaPitch) < 1e-5) return;

        long expanded = (long) (deltaPitch * EXPANSION_MULT);
        if (expanded <= 0) return;

        gcdExpansionBuffer.add(expanded);

        if (gcdExpansionBuffer.size() >= GCD_SAMPLE_TARGET) {
            long rollingGcd = gcdExpansionBuffer.get(0);

            for (int i = 1; i < gcdExpansionBuffer.size(); i++) {
                rollingGcd = computeEuclideanGCD(rollingGcd, gcdExpansionBuffer.get(i));
            }

            double candidateGcd = (double) rollingGcd / EXPANSION_MULT;

            // Minecraft Sensitivity GCD boundary assertions
            if (candidateGcd >= 0.0008D && candidateGcd <= 1.5D) {
                // Smooth and stabilize against micro-jitter
                if (currentGcd == 0.0D || Math.abs(currentGcd - candidateGcd) < 0.001D) {
                    currentGcd = candidateGcd;
                } else if (candidateGcd < currentGcd && (currentGcd % candidateGcd < 0.001D)) {
                    // Refined downward to a smaller common divisor
                    currentGcd = candidateGcd;
                }
            }

            gcdExpansionBuffer.clear();
        }
    }

    private long computeEuclideanGCD(long a, long b) {
        while (b > 0) {
            long temp = b;
            b = a % b;
            a = temp;
        }
        return a;
    }

    private float wrapDegrees(float angle) {
        angle %= 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }
}