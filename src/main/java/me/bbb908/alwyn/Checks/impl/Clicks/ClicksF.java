package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksF extends ClickPatternCheck {

    private static final int BUFFER_LENGTH = 50;

    private final Deque<Long> attacks = new ArrayDeque<>();
    private final Deque<Long> deviations = new ArrayDeque<>();

    private final Deque<Long> slowSamples = new ArrayDeque<>();
    private double slowLastAverage;
    private double slowVl;

    private final Deque<Long> stabilitySamples = new ArrayDeque<>();
    private final Deque<Long> recentSwings = new ArrayDeque<>();
    private double stabilityLastAverage;
    private double stabilityLastDeviation;
    private int stabilityVl;

    private double vl;
    private long lastSwing;
    private long lastSlowSwing;
    private long started = System.currentTimeMillis();

    public ClicksF() {
        super("F", 2, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long now) {
        long swingDifference = now - lastSwing;
        lastSwing = now;

        if (shouldResetSample(now, swingDifference)) {
            attacks.clear();
            slowSamples.clear();
            stabilitySamples.clear();
            recentSwings.clear();
            lastSlowSwing = 0L;
            return;
        }

        evaluateSlowClick(now);

        if (attacks.isEmpty()) {
            started = now;
        }
        attacks.add(swingDifference);

        if (attacks.size() >= BUFFER_LENGTH) {
            double standardDeviation = standardDeviation(attacks);
            deviations.add((long) standardDeviation);
            attacks.clear();

            if (deviations.size() >= 3) {
                double std = standardDeviation(deviations);
                long length = now - started;

                if (std < 25 && length < 4000) {
                    vl += std < 10 ? 2 : 1;
                    if (vl > 2) {
                        addViolation(10, "low deviation (sd:" + formatDouble(std, 3)
                                + " t:" + formatDouble(length / 1000d, 2) + ")");
                    }
                } else if (vl > 0) {
                    vl -= 0.1;
                    vl *= 0.9;
                }
                deviations.clear();
            }
        }
    }

    private void evaluateSlowClick(long now) {
        while (!recentSwings.isEmpty() && now - recentSwings.peekFirst() >= 1000L) {
            recentSwings.removeFirst();
        }
        int previousCps = recentSwings.size();
        recentSwings.addLast(now);

        if (lastSlowSwing == 0L) {
            lastSlowSwing = now;
            return;
        }
        long delay = now - lastSlowSwing;
        lastSlowSwing = now;

        slowSamples.addLast(delay);
        while (slowSamples.size() > 20) {
            slowSamples.removeFirst();
        }
        if (slowSamples.size() == 20) {
            double average = mean(slowSamples);
            double squaredSum = 0.0;
            for (long sample : slowSamples) {
                double difference = sample - average;
                squaredSum += difference * difference;
            }
            double sqrtDeviation = Math.sqrt(squaredSum);

            if (sqrtDeviation < 150.0 && average > 100.0
                    && Math.abs(average - slowLastAverage) <= 5.0) {
                if (++slowVl > 2.0) {
                    addViolation(5, "low deviation, slow clicking (sqrt:" + formatDouble(sqrtDeviation, 1)
                            + " avg:" + formatDouble(average, 2) + ")");
                }
            } else {
                slowVl = Math.max(slowVl - 0.125, 0.0);
            }
            slowLastAverage = average;
            slowSamples.clear();
        }

        if (delay > 1L && delay < 200L && previousCps > 6) {
            stabilitySamples.addLast(delay);
            while (stabilitySamples.size() > 30) {
                stabilitySamples.removeFirst();
            }
            if (stabilitySamples.size() == 30) {
                double average = mean(stabilitySamples);
                double deviation = standardDeviation(stabilitySamples);
                double deltaDeviation = Math.abs(deviation - stabilityLastDeviation);
                double deltaAverage = Math.abs(average - stabilityLastAverage);
                double delta = Math.abs(deltaDeviation - deltaAverage);

                if (deviation < 30.0 && deltaDeviation <= 4.0
                        && deltaAverage < 11.0 && delta > 0.5) {
                    if (++stabilityVl > 3) {
                        addViolation(5, "stable swing deviation (std:" + formatDouble(deviation, 2)
                                + " avg:" + formatDouble(average, 2) + ")");
                    }
                } else {
                    stabilityVl = 0;
                }
                stabilityLastDeviation = deviation;
                stabilityLastAverage = average;
                stabilitySamples.clear();
            }
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        attacks.clear();
        deviations.clear();
        slowSamples.clear();
        stabilitySamples.clear();
        recentSwings.clear();
        slowLastAverage = 0;
        slowVl = 0;
        stabilityLastAverage = 0;
        stabilityLastDeviation = 0;
        stabilityVl = 0;
        vl = 0;
        lastSwing = 0L;
        lastSlowSwing = 0L;
        started = System.currentTimeMillis();
    }
}
