package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksW extends AutoClickerCheck {

    private final Deque<Integer> samples = new ArrayDeque<>();
    private final Deque<Double> deviationChanges = new ArrayDeque<>();
    private double lastStd;

    public ClicksW() {
        super("W", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (!canClick()) {
            return;
        }

        if (flying <= 5) {
            samples.addLast(flying);
        }

        if (samples.size() == 100) {
            double std = sampleStd(samples);

            if (lastStd != 0.0) {
                double sdd = Math.abs(std - lastStd);
                deviationChanges.addLast(sdd);

                if (deviationChanges.size() == 3) {
                    double kurtosis = sampleKurtosis(samples);
                    double skewness = sampleSkewness(samples);
                    double averageSdd = mean(deviationChanges);
                    double cps = 20.0 / mean(samples);

                    if (averageSdd < 0.1 && kurtosis > 1.0 && skewness > 1.0
                            && std > 0.4 && std < 0.9) {
                        if (increase(Math.abs(1.0 + averageSdd)) > 1.5) {
                            fail("* Generic"
                                    + " std:" + formatDouble(std, 3)
                                    + " asdd:" + formatDouble(averageSdd, 3)
                                    + " ku:" + formatDouble(kurtosis, 3)
                                    + " cps:" + formatDouble(cps, 2));
                        }
                    } else {
                        decrease(0.45);
                    }

                    while (deviationChanges.size() > 1) {
                        deviationChanges.removeFirst();
                    }
                }
            }

            samples.clear();
            lastStd = std;
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        samples.clear();
        deviationChanges.clear();
        lastStd = 0.0;
    }
}
