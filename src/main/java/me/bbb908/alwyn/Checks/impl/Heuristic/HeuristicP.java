package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayList;
import java.util.List;

public class HeuristicP extends Check {

    // Number of continuous movement ticks required to calculate entropy
    private static final int WINDOW_SIZE = 35;
    
    // Order m = 3 gives 3! = 6 possible permutations.
    // ln(6) is the maximum theoretical Shannon entropy for order 3.
    private static final double LN_6 = Math.log(6.0);

    // Permutation Entropy Thresholds
    private static final double MIN_HUMAN_ENTROPY = 0.82; // Below this = unnatural Bézier/PID/spline smoothing

    private final List<Double> velocitySamples = new ArrayList<>(WINDOW_SIZE);
    private int combatTicks = 0;

    public HeuristicP() {
        super("Aim", "P", CheckType.Heuristic, 10, CheckStatus.Active);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        // Track combat window (sample 40 ticks = 2 seconds after every attack)
        if (PacketCategoryUtil.isAttackPacket(event)) {
            combatTicks = 40;
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) {
            return;
        }

        RotationPacker rotation = getProfile().getRotationPacker();
        if (rotation == null || rotation.lastRotation == null) {
            return;
        }

        if (combatTicks > 0) {
            combatTicks--;

            // Calculate instantaneous angular velocity magnitude (degrees per tick)
            double deltaYaw = Math.abs(rotation.signedDeltaYaw);
            double deltaPitch = Math.abs(rotation.signedDeltaPitch);
            double angularVelocity = Math.hypot(deltaYaw, deltaPitch);

            // Filter out idle crosshairs and micro-drifts (sub-mickey movements)
            // Analyzing entropy on dead stops creates false deterministic patterns.
            if (angularVelocity > 0.4) {
                velocitySamples.add(angularVelocity);
            }

            // Once we collect enough continuous active samples, analyze the series
            if (velocitySamples.size() >= WINDOW_SIZE) {
                evaluateEntropy();
                velocitySamples.clear();
            }
        } else {
            // Decay buffer when outside of combat
            decreaseBuffer(0.05);
            if (!velocitySamples.isEmpty()) {
                velocitySamples.clear();
            }
        }
    }

    private void evaluateEntropy() {
        // Ensure the movement sequence has enough dynamic range (variance)
        // If the player holds down a key that spins them at a constant rate, skip check.
        if (getStandardDeviation(velocitySamples) < 0.15) {
            return;
        }

        double normalizedEntropy = calculatePermutationEntropy(velocitySamples);

        // Case 1: Over-smoothed / Spline / Bézier Aim
        if (normalizedEntropy < MIN_HUMAN_ENTROPY) {
            double violationSeverity = (MIN_HUMAN_ENTROPY - normalizedEntropy) * 4.0;
            if (increaseBuffer(violationSeverity) > 4.5) {
                flag(String.format("Low Entropy (Smoother/Spline) H=%.3f, Buf=%.2f", normalizedEntropy, getBuffer()));
            }
        }
        // Case 3: Natural Human Neuromuscular Band
        else {
            decreaseBuffer(0.5);
        }
    }

    /**
     * Calculates the normalized Bandt-Pompe Permutation Entropy of order m = 3, tau = 1
     */
    private double calculatePermutationEntropy(List<Double> data) {
        int n = data.size();
        int m = 3; // Embedding dimension
        int[] patternCounts = new int[6]; // 3! = 6 possible ordinal patterns
        int totalPatterns = n - m + 1;

        for (int i = 0; i < totalPatterns; i++) {
            double x0 = data.get(i);
            double x1 = data.get(i + 1);
            double x2 = data.get(i + 2);

            int patternIndex = getOrdinalPattern(x0, x1, x2);
            patternCounts[patternIndex]++;
        }

        // Calculate Shannon Entropy: H = -sum(p * ln(p))
        double entropy = 0.0;
        for (int count : patternCounts) {
            if (count > 0) {
                double p = (double) count / totalPatterns;
                entropy -= p * Math.log(p);
            }
        }

        // Normalize between 0.0 and 1.0 by dividing by ln(m!)
        return entropy / LN_6;
    }

    /**
     * Maps a triplet (x0, x1, x2) into its unique permutation index [0, 5].
     */
    private int getOrdinalPattern(double x0, double x1, double x2) {
        if (x0 <= x1 && x1 <= x2) return 0; // (0, 1, 2)
        if (x0 <= x2 && x2 < x1)  return 1; // (0, 2, 1)
        if (x1 < x0  && x0 <= x2) return 2; // (1, 0, 2)
        if (x1 <= x2 && x2 < x0)  return 3; // (1, 2, 0)
        if (x2 < x0  && x0 <= x1) return 4; // (2, 0, 1)
        return 5;                           // (2, 1, 0)
    }

    private double getStandardDeviation(List<Double> list) {
        double sum = 0.0;
        for (double d : list) sum += d;
        double mean = sum / list.size();

        double variance = 0.0;
        for (double d : list) {
            variance += Math.pow(d - mean, 2);
        }
        return Math.sqrt(variance / list.size());
    }
}