package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class ClicksM extends ClickPatternCheck {

    private static final int FLY_SAMPLE_SIZE = 100;
    private static final int TIMING_SAMPLE_SIZE = 20;
    private static final int TICKS_FOR_PAUSE = 10;

    private final Deque<Double> firstFlyTicks = new ArrayDeque<>();
    private final Deque<Double> secondFlyTicks = new ArrayDeque<>();
    private final Deque<Double> firstTimingTicks = new ArrayDeque<>();
    private final Deque<Double> secondTimingTicks = new ArrayDeque<>();

    private List<Double> flyTimingFirst;
    private List<Double> flyTimingSecond;
    private List<Double> tickTimingFirst;
    private List<Double> tickTimingSecond;

    private double ticks;
    private double ticksFly;
    private double ticksArm;
    private double lastV1;
    private boolean pause;
    private long lastSwing;
    private long lastEventTickIndex = Long.MIN_VALUE;

    public ClicksM() {
        super("M", 2, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long now) {
        long swingDifference = now - lastSwing;
        lastSwing = now;

        if (shouldResetSample(now, swingDifference)) {
            resetTimingSamples();
            lastEventTickIndex = estimatedClientTick(now);
            return;
        }

        long currentTick = estimatedClientTick(now);
        if (lastEventTickIndex == Long.MIN_VALUE) {
            lastEventTickIndex = currentTick;
        }
        double elapsedTicks = Math.max(0L, currentTick - lastEventTickIndex);
        lastEventTickIndex = currentTick;

        ticks += elapsedTicks;
        ticksFly += elapsedTicks;

        if (pause) {
            pause = false;
        }
        if (ticks > TICKS_FOR_PAUSE) {
            pause = true;
        }

        if (!pause) {
            addEvicting(firstFlyTicks, ticks, FLY_SAMPLE_SIZE);
            if (firstFlyTicks.size() >= FLY_SAMPLE_SIZE) {
                addEvicting(secondFlyTicks, firstFlyTicks.peekFirst(), FLY_SAMPLE_SIZE);
            }
        }
        ticks = 0;

        ticksArm++;

        if (ticksFly++ >= TIMING_SAMPLE_SIZE) {
            double tpt = ticksArm / ticksFly;
            ticksFly = 0;
            ticksArm = 0;

            if (pause) {
                pause = false;
            }
            if (tpt <= 0.2 || tpt > 1.0) {
                pause = true;
            }

            if (!pause) {
                addEvicting(firstTimingTicks, tpt, TIMING_SAMPLE_SIZE);
                if (firstTimingTicks.size() >= TIMING_SAMPLE_SIZE) {
                    addEvicting(secondTimingTicks, firstTimingTicks.peekFirst(), TIMING_SAMPLE_SIZE);
                    if (secondTimingTicks.size() >= TIMING_SAMPLE_SIZE) {
                        tickTimingFirst = new ArrayList<>(firstTimingTicks);
                        tickTimingSecond = new ArrayList<>(secondTimingTicks);
                    }
                }
            }
        }

        if (firstFlyTicks.size() >= FLY_SAMPLE_SIZE && secondFlyTicks.size() >= FLY_SAMPLE_SIZE) {
            flyTimingFirst = new ArrayList<>(firstFlyTicks);
            flyTimingSecond = new ArrayList<>(secondFlyTicks);
        }

        if (tickTimingFirst != null && tickTimingSecond != null
                && flyTimingFirst != null && flyTimingSecond != null) {
            evaluate();
        }
    }

    private void evaluate() {
        double x1 = round(sampleSkewness(tickTimingFirst), 4);
        double x2 = round(sampleSkewness(tickTimingSecond), 4);
        double x3 = round(sampleSkewness(flyTimingFirst), 4);
        double x4 = round(sampleSkewness(flyTimingSecond), 4);

        double k1 = round(sampleKurtosis(tickTimingFirst), 4);
        double k2 = round(sampleKurtosis(tickTimingSecond), 4);
        double k3 = round(sampleKurtosis(flyTimingFirst), 4);
        double k4 = round(sampleKurtosis(flyTimingSecond), 4);

        double v1 = round(sampleVariance(tickTimingFirst), 4);
        double v2 = round(sampleVariance(tickTimingSecond), 4);
        double v3 = round(sampleVariance(flyTimingFirst), 4);
        double v4 = round(sampleVariance(flyTimingSecond), 4);

        double deltaSlowdown = round(Math.abs(v3 - v4), 4);
        double deltaKdown = round(Math.abs(k3 - k4), 4);
        double kDelta = round(Math.abs(k1 - k2), 4);
        double xMean = round((x1 + x2 + x3) / 3.0, 4);
        double v1Delta = round(Math.abs(lastV1 - v1), 4);

        double swingRate1 = sum(tickTimingFirst) / FLY_SAMPLE_SIZE;
        double swingRate2 = sum(tickTimingSecond) / FLY_SAMPLE_SIZE;
        double swingRate3 = mean(flyTimingFirst);
        double swingRate4 = mean(flyTimingSecond);

        double swingRateAverage = (swingRate1 + swingRate2 + swingRate3 + swingRate4) / 4.0;
        double deltaSwingRate = Math.abs(swingRate1 - swingRate2);

        if (xMean < 0.75
                && x4 < 2
                && kDelta < 1.5
                && k3 < 0.75
                && k4 < 2.515
                && deltaSlowdown < 1
                && (v1 < 1.0E-4 || v1Delta < 0.01)
                && swingRateAverage > 0.50
                && deltaSwingRate < 0.75
                && swingRateAverage < 1.3
                && deltaKdown < 0.8
                && deltaSlowdown > 0.05) {
            addViolation(5, "click timing distribution (xMean:" + formatDouble(xMean, 3)
                    + " k4:" + formatDouble(k4, 3)
                    + " dSlow:" + formatDouble(deltaSlowdown, 3)
                    + " rate:" + formatDouble(swingRateAverage, 2) + ")");
        }

        lastV1 = v1;
    }

    private static void addEvicting(Deque<Double> deque, double value, int maxSize) {
        if (deque.size() >= maxSize) {
            deque.removeFirst();
        }
        deque.addLast(value);
    }

    private void resetTimingSamples() {
        firstFlyTicks.clear();
        secondFlyTicks.clear();
        firstTimingTicks.clear();
        secondTimingTicks.clear();
        flyTimingFirst = null;
        flyTimingSecond = null;
        tickTimingFirst = null;
        tickTimingSecond = null;
        ticks = 0;
        ticksFly = 0;
        ticksArm = 0;
        pause = false;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        resetTimingSamples();
        lastV1 = 0;
        lastSwing = 0L;
        lastEventTickIndex = Long.MIN_VALUE;
    }
}
