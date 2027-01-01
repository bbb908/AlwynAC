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

    private static final int WINDOW_SIZE = 35;
    
    private static final double LN_6 = Math.log(6.0);

    private static final double MIN_HUMAN_ENTROPY = 0.82;

    private final List<Double> velocitySamples = new ArrayList<>(WINDOW_SIZE);
    private int combatTicks = 0;

    public HeuristicP() {
        super("Aim", "P", CheckType.Heuristic, 10, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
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

            double deltaYaw = Math.abs(rotation.signedDeltaYaw);
            double deltaPitch = Math.abs(rotation.signedDeltaPitch);
            double angularVelocity = Math.hypot(deltaYaw, deltaPitch);

            if (angularVelocity > 0.4) {
                velocitySamples.add(angularVelocity);
            }

            if (velocitySamples.size() >= WINDOW_SIZE) {
                evaluateEntropy();
                velocitySamples.clear();
            }
        } else {
            decreaseBuffer(0.05);
            if (!velocitySamples.isEmpty()) {
                velocitySamples.clear();
            }
        }
    }

    private void evaluateEntropy() {
        if (getStandardDeviation(velocitySamples) < 0.15) {
            return;
        }

        double normalizedEntropy = calculatePermutationEntropy(velocitySamples);

        if (normalizedEntropy < MIN_HUMAN_ENTROPY) {
            double violationSeverity = (MIN_HUMAN_ENTROPY - normalizedEntropy) * 4.0;
            if (increaseBuffer(violationSeverity) > 4.5) {
                flag(String.format("Low Entropy (Smoother/Spline) H=%.3f, Buf=%.2f", normalizedEntropy, getBuffer()));
            }
        }
        else {
            decreaseBuffer(0.5);
        }
    }

    private double calculatePermutationEntropy(List<Double> data) {
        int n = data.size();
        int m = 3;
        int[] patternCounts = new int[6];
        int totalPatterns = n - m + 1;

        for (int i = 0; i < totalPatterns; i++) {
            double x0 = data.get(i);
            double x1 = data.get(i + 1);
            double x2 = data.get(i + 2);

            int patternIndex = getOrdinalPattern(x0, x1, x2);
            patternCounts[patternIndex]++;
        }

        double entropy = 0.0;
        for (int count : patternCounts) {
            if (count > 0) {
                double p = (double) count / totalPatterns;
                entropy -= p * Math.log(p);
            }
        }

        return entropy / LN_6;
    }

    private int getOrdinalPattern(double x0, double x1, double x2) {
        if (x0 <= x1 && x1 <= x2) return 0;
        if (x0 <= x2 && x2 < x1)  return 1;
        if (x1 < x0  && x0 <= x2) return 2;
        if (x1 <= x2 && x2 < x0)  return 3;
        if (x2 < x0  && x0 <= x1) return 4;
        return 5;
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

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        velocitySamples.clear();
        combatTicks = 0;
    }
}