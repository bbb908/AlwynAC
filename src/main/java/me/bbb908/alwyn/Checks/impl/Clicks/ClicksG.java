package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public class ClicksG extends ClickPatternCheck {

    private static final int BUFFER_LENGTH = 100;

    private final Deque<Long> attacks = new ArrayDeque<>();
    private final Deque<Long> entropySamples = new ArrayDeque<>();

    private double vl;
    private long lastSwing;
    private long started = System.currentTimeMillis();

    public ClicksG() {
        super("G", 2, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long now) {
        long swingDifference = now - lastSwing;
        lastSwing = now;

        if (shouldResetSample(now, swingDifference)) {
            attacks.clear();
            return;
        }

        if (attacks.isEmpty()) {
            started = now;
        }
        attacks.add(swingDifference);

        if (attacks.size() >= BUFFER_LENGTH) {
            double entropy = entropy(attacks);
            entropySamples.add((long) entropy);
            long length = now - started;

            if (entropy <= 1 && entropy >= 0.35 && length < 4000) {
                vl += 2;
                if (vl > 1) {
                    addViolation(5, "low entropy (e:" + formatDouble(entropy, 3)
                            + " t:" + formatDouble(length / 1000d, 2) + ")");
                }
            } else if (vl > 0) {
                vl -= 0.2;
                vl *= 0.98;
            }
            attacks.clear();
        }

        if (entropySamples.size() >= 4) {
            double std = standardDeviation(entropySamples);
            long length = now - started;

            if (std < 0.3 && length < 4000) {
                vl += 2;
                if (vl > 3) {
                    addViolation(5, "balanced entropy (sd:" + formatDouble(std, 3)
                            + " t:" + formatDouble(length / 1000d, 2) + ")");
                }
            } else if (vl > 0) {
                vl -= 0.2;
                vl *= 0.98;
            }
            entropySamples.clear();
        }
    }

    private static <T extends Number> double entropy(Collection<T> values) {
        if (values.isEmpty()) {
            return 0;
        }

        Map<T, Integer> valueCounts = new HashMap<>();
        int totalCount = 0;
        for (T value : values) {
            if (value != null) {
                valueCounts.put(value, valueCounts.getOrDefault(value, 0) + 1);
                totalCount++;
            }
        }

        double entropy = 0;
        for (int count : valueCounts.values()) {
            double probability = (double) count / totalCount;
            entropy -= probability * log2(probability);
        }
        return entropy;
    }

    private static double log2(double x) {
        return Math.log(x) / Math.log(2);
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        attacks.clear();
        entropySamples.clear();
        vl = 0;
        lastSwing = 0L;
        started = System.currentTimeMillis();
    }
}
