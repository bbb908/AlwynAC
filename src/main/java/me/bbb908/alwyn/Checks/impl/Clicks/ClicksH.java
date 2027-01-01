package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;

public class ClicksH extends ClickPatternCheck {

    private static final int BUFFER_LENGTH = 10;

    private final Deque<Long> attacks = new ArrayDeque<>();
    private final Deque<Long> spikeTimestamps = new ArrayDeque<>();
    private final Deque<Long> dropTimestamps = new ArrayDeque<>();

    private final Deque<Double> cpsSamples = new ArrayDeque<>();
    private long cpsBucket = Long.MIN_VALUE;
    private int cpsBucketCount;
    private int cpsGraphVl;

    private double vl;
    private double lastCPS;
    private long lastSwing;
    private long started = System.currentTimeMillis();

    public ClicksH() {
        super("H", 2, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long now) {
        long swingDifference = now - lastSwing;
        lastSwing = now;

        if (swingDifference > 10000) {
            spikeTimestamps.clear();
            dropTimestamps.clear();
        }

        if (swingDifference > 3000) {
            return;
        }

        if (shouldResetSample(now, swingDifference)) {
            attacks.clear();
            return;
        }

        evaluateCpsGraph(now);

        if (attacks.isEmpty()) {
            started = now;
        }
        attacks.add(swingDifference);

        if (attacks.size() >= BUFFER_LENGTH) {
            double cps = cpsOf(attacks);
            double difference = cps - lastCPS;

            if (difference > 0.45) {
                spikeTimestamps.add(now);
            }
            if (difference < -0.45) {
                dropTimestamps.add(now);
            }

            lastCPS = cps;
            attacks.clear();
        }

        if (spikeTimestamps.size() >= 3) {
            double std = standardDeviation(spikeTimestamps);
            spikeTimestamps.clear();
            if (std < 1200) {
                if (++vl > 3) {
                    addViolation(5, "balanced randomization (std:" + formatDouble(std / 1000d, 3) + ")");
                }
            } else if (vl > 0) {
                vl -= 0.2;
                vl *= 0.98;
            }
        }

        if (dropTimestamps.size() >= 3) {
            double std = standardDeviation(dropTimestamps);
            dropTimestamps.clear();
            if (std < 1200) {
                if (++vl > 3) {
                    addViolation(5, "balanced randomization (std:" + formatDouble(std / 1000d, 3) + ")");
                }
            } else if (vl > 0) {
                vl -= 0.2;
                vl *= 0.98;
            }
        }
    }

    private void evaluateCpsGraph(long now) {
        long bucket = now / 1000L;
        if (cpsBucket == Long.MIN_VALUE) {
            cpsBucket = bucket;
        }
        if (bucket != cpsBucket) {
            if (cpsBucketCount > 0) {
                processCpsWindow(cpsBucketCount);
            }
            cpsBucket = bucket;
            cpsBucketCount = 0;
        }
        cpsBucketCount++;
    }

    private void processCpsWindow(int cps) {
        if (cps <= 9) {
            return;
        }
        cpsSamples.addLast((double) cps);
        if (cpsSamples.size() < 10) {
            return;
        }

        double largest = 0.0;
        for (double sample : cpsSamples) {
            if (sample > largest) {
                largest = sample;
            }
        }

        int negatives = 0;
        for (double sample : cpsSamples) {
            double value = 2.0 * sample / largest;
            if (!(value > 1.0 && value < 2.0)) {
                negatives++;
            }
        }

        double average = mean(cpsSamples);
        double deltaCps = Math.abs(average - cps);
        if (negatives == 1 && deltaCps <= 1.0) {
            if (++cpsGraphVl > 2) {
                addViolation(5, "CPS outlier graph (avg:" + formatDouble(average, 2)
                        + " delta:" + formatDouble(deltaCps, 2) + ")");
            }
        } else {
            cpsGraphVl = 0;
        }
        cpsSamples.clear();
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
        spikeTimestamps.clear();
        dropTimestamps.clear();
        cpsSamples.clear();
        cpsBucket = Long.MIN_VALUE;
        cpsBucketCount = 0;
        cpsGraphVl = 0;
        vl = 0;
        lastCPS = 0;
        lastSwing = 0L;
        started = System.currentTimeMillis();
    }
}
