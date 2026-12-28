package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.PlayerData.Profile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class ClicksL extends ClickTickAlignedCheck {

    private final Deque<Integer> intervalDeltas = new ArrayDeque<>();
    private long lastTickIndex = Long.MIN_VALUE;
    private int lastDelta = -1;
    private double lastAverage;
    private double lastDeviation;
    private double lastKurtosis = Double.NaN;
    private double lastSkewness = Double.NaN;
    private double distributionVl;

    public ClicksL() {
        super("L", 2, CheckStatus.Experimental);
    }

    @Override
    protected void onArmSwing(long now) {
        Profile profile = getProfile();
        boolean exempt = isSpectator()
                || profile.isDiggingBlock()
                || now - profile.getLastDigEnd() < 200L
                || profile.isRecentlyPlacing(now);

        long currentTick = estimatedClientTick(now);
        if (lastTickIndex == Long.MIN_VALUE) {
            lastTickIndex = currentTick;
        }

        long tickDelta = Math.max(0L, currentTick - lastTickIndex);
        lastTickIndex = currentTick;
        int previousDelta = lastDelta;
        lastDelta = (int) Math.min(tickDelta, 1000L);

        if (exempt) {
            intervalDeltas.clear();
            return;
        }
        if (previousDelta < 0 || tickDelta >= 4 || previousDelta >= 4) {
            return;
        }

        int delta = Math.abs((int) tickDelta - previousDelta);
        intervalDeltas.addLast(delta);
        while (intervalDeltas.size() > 10) {
            intervalDeltas.removeFirst();
        }
        if (intervalDeltas.size() < 10) {
            return;
        }

        double average = mean(intervalDeltas);
        double deviation = standardDeviation(intervalDeltas);
        double kurtosis = sampleKurtosis(intervalDeltas);
        double skewness = sampleSkewness(intervalDeltas);

        boolean sameDistribution = Math.abs(average - lastAverage) <= 1e-9
                && Math.abs(deviation - lastDeviation) <= 1e-9
                && Double.compare(kurtosis, lastKurtosis) == 0
                && Double.compare(skewness, lastSkewness) == 0;

        if (average < 2.5 && average > 1.5 && sameDistribution && deviation < 30.0) {
            if (++distributionVl > 4) {
                addViolation(5, "repeated tick-interval delta distribution (avg:"
                        + formatDouble(average, 2) + " dev:"
                        + formatDouble(deviation, 2) + ")");
            }
        } else {
            distributionVl = Math.max(distributionVl - 0.45, 0.0);
        }

        lastAverage = average;
        lastDeviation = deviation;
        lastKurtosis = kurtosis;
        lastSkewness = skewness;
        intervalDeltas.clear();
    }

    @Override
    protected void analyzeClicks() {
        List<Integer> delays = new ArrayList<>();
        int delaySinceLastClick = 0;

        for (TickAction tickAction : tickActions) {
            if (tickAction == TickAction.CLICK || tickAction == TickAction.ATTACK) {
                if (delaySinceLastClick > 0) {
                    delays.add(delaySinceLastClick);
                }
                delaySinceLastClick = 0;
            } else {
                delaySinceLastClick++;
            }
        }

        if (delays.isEmpty()) {
            return;
        }

        int lastDelay = delays.get(0);
        int streak = 1;
        int offendingDelay = -1;

        for (Integer delay : delays) {
            if (delay == lastDelay) {
                streak++;
                int streakLimit = 10;
                if (lastDelay > 1) {
                    streakLimit += 2;
                }
                if (lastDelay > 2) {
                    streakLimit += 2;
                }
                if (lastDelay > 3) {
                    streakLimit += 2;
                }
                if (streak > streakLimit) {
                    offendingDelay = lastDelay;
                    break;
                }
            } else {
                streak = 1;
            }
            lastDelay = delay;
        }

        if (offendingDelay != -1) {
            addViolation(5, "repetitive delay between clicks (" + offendingDelay + " tick interval)");
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        intervalDeltas.clear();
        lastTickIndex = Long.MIN_VALUE;
        lastDelta = -1;
        lastAverage = 0;
        lastDeviation = 0;
        lastKurtosis = Double.NaN;
        lastSkewness = Double.NaN;
        distributionVl = 0;
    }
}
