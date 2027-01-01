package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;

public class ClicksJ extends ClickPatternCheck {

    private static final int BUFFER_LENGTH = 25;

    private final Deque<Long> attacks = new ArrayDeque<>();

    private final Deque<Double> tickRates = new ArrayDeque<>();
    private long lastTickIndex = Long.MIN_VALUE;
    private double lastVariance;
    private int tickRateVl;

    private double vl;
    private long lastSwing;

    public ClicksJ() {
        super("J", 2, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long now) {
        long swingDifference = now - lastSwing;
        lastSwing = now;

        if (shouldResetSample(now, swingDifference)) {
            attacks.clear();
            tickRates.clear();
            lastTickIndex = estimatedClientTick(now);
            return;
        }

        evaluateTickKurtosis(now);

        attacks.offerFirst(swingDifference);

        if (attacks.size() >= BUFFER_LENGTH) {
            double kurtosis = kurtosisOf(attacks) / 1000d;
            if (kurtosis < 6) {
                if (++vl > 15) {
                    addViolation(vl > 24 ? 5 : 2.5, "low kurtosis (h:" + ((int) kurtosis) + ")");
                    attacks.clear();
                }
            } else if (vl > 0) {
                vl -= 0.1;
                vl *= 0.98;
            }
            if (!attacks.isEmpty()) {
                attacks.removeLast();
            }
        }
    }

    private void evaluateTickKurtosis(long now) {
        long currentTick = estimatedClientTick(now);
        if (lastTickIndex == Long.MIN_VALUE) {
            lastTickIndex = currentTick;
            return;
        }
        long tickDelta = Math.max(0L, currentTick - lastTickIndex);
        lastTickIndex = currentTick;

        tickRates.addLast((double) tickDelta);
        while (tickRates.size() > 100) {
            tickRates.removeFirst();
        }
        if (tickRates.size() < 100) {
            return;
        }

        double kurtosis = sampleKurtosis(tickRates);
        double variance = sampleVariance(tickRates);
        double rateSum = sum(tickRates);
        double deltaVariance = Math.abs(variance - lastVariance);

        if (kurtosis < -0.05 && rateSum > 150 && rateSum < 300
                && variance < 0.7215 && deltaVariance > 0.1) {
            if (++tickRateVl > 3) {
                addViolation(5, "tick-rate kurtosis (k:" + formatDouble(kurtosis, 3)
                        + " var:" + formatDouble(variance, 3)
                        + " sum:" + formatDouble(rateSum, 1) + ")");
            }
        } else if (tickRateVl > 0) {
            tickRateVl--;
        }
        lastVariance = variance;
    }

    private double kurtosisOf(Collection<? extends Number> input) {
        double sum = 0;
        int amount = 0;
        for (Number number : input) {
            sum += number.doubleValue();
            ++amount;
        }
        if (amount < 3.0) {
            return 0.0;
        }

        double d2 = amount * (amount + 1.0)
                / ((amount - 1.0) * (amount - 2.0) * (amount - 3.0));
        double d3 = 3.0 * Math.pow(amount - 1.0, 2.0)
                / ((amount - 2.0) * (amount - 3.0));
        double average = sum / amount;

        double s2 = 0.0;
        double s4 = 0.0;
        for (Number number : input) {
            double difference = average - number.doubleValue();
            s2 += Math.pow(difference, 2);
            s4 += Math.pow(difference, 4);
        }
        return d2 * (s4 / Math.pow(s2 / sum, 2)) - d3;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        attacks.clear();
        tickRates.clear();
        lastTickIndex = Long.MIN_VALUE;
        lastVariance = 0;
        tickRateVl = 0;
        vl = 0;
        lastSwing = 0L;
    }
}
