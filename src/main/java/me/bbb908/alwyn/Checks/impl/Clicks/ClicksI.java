package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.Set;

public class ClicksI extends ClickPatternCheck {

    private static final int BUFFER_LENGTH = 10;

    private final Deque<Long> attacks = new ArrayDeque<>();
    private final LinkedList<Double> pattern = new LinkedList<>();

    private final Deque<Long> accelerations = new ArrayDeque<>();
    private long lastDelay;
    private int accelerationVl;

    private double vl;
    private double lastCPS;
    private long lastSwing;
    private long started = System.currentTimeMillis();

    public ClicksI() {
        super("I", 2, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long now) {
        long swingDifference = now - lastSwing;
        lastSwing = now;

        if (shouldResetSample(now, swingDifference)) {
            attacks.clear();
            accelerations.clear();
            lastDelay = 0L;
            return;
        }

        evaluateAcceleration(swingDifference);

        if (attacks.isEmpty()) {
            started = now;
        }
        attacks.add(swingDifference);

        if (attacks.size() >= BUFFER_LENGTH) {
            double cps = cpsOf(attacks);
            double difference = cps - lastCPS;
            if (difference != 0.0) {
                pattern.add(difference);
            }
            lastCPS = cps;
            attacks.clear();
        }

        if (pattern.size() >= 100) {
            if (hasRepetitivePattern(pattern, 0.001)) {
                if (++vl > 10) {
                    addViolation(10, "repetitive click pattern (last delta:"
                            + formatDouble(pattern.getLast(), 3) + ")");
                }
            } else if (vl > 0) {
                vl -= 0.2;
                vl *= 0.98;
            }
            pattern.clear();
        }
    }

    private void evaluateAcceleration(long delay) {
        if (delay <= 1L || delay >= 140L) {
            lastDelay = delay;
            return;
        }
        long acceleration = Math.abs(delay - lastDelay);
        lastDelay = delay;

        accelerations.addLast(acceleration);
        while (accelerations.size() > 20) {
            accelerations.removeFirst();
        }
        if (accelerations.size() < 20) {
            return;
        }

        Set<Long> distinct = new HashSet<>(accelerations);
        int duplicates = 20 - distinct.size();
        if (duplicates >= 19) {
            if (++accelerationVl > 1) {
                addViolation(5, "repetitive click acceleration (duplicates:" + duplicates + "/20)");
            }
        } else if (accelerationVl > 0) {
            accelerationVl--;
        }
    }

    private boolean hasRepetitivePattern(LinkedList<Double> list, double threshold) {
        int length = list.size();

        for (int patternLength = 2; patternLength <= length / 2; patternLength++) {
            boolean isRepetitive = true;
            for (int i = 0; i < length - patternLength; i++) {
                if (!list.get(i).equals(list.get(i + patternLength))) {
                    isRepetitive = false;
                    break;
                }
            }
            if (isRepetitive) {
                return true;
            }
        }

        for (int i = 0; i < length - 1; i++) {
            if (Math.abs(list.get(i) - list.get(i + 1)) <= threshold) {
                return true;
            }
        }
        return false;
    }

    private double cpsOf(Collection<? extends Number> input) {
        return 20d / sumOf(input) * 50d;
    }

    private double sumOf(Collection<? extends Number> input) {
        double value = 0;
        for (Number number : input) {
            value += number.doubleValue();
        }
        return value;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        attacks.clear();
        pattern.clear();
        accelerations.clear();
        lastDelay = 0L;
        accelerationVl = 0;
        vl = 0;
        lastCPS = 0;
        lastSwing = 0L;
        started = System.currentTimeMillis();
    }
}
