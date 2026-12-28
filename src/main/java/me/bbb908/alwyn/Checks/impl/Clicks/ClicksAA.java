package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksAA extends AutoClickerCheck {

    private final Deque<Integer> samples = new ArrayDeque<>();

    public ClicksAA() {
        super("AA", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (!canClick()) {
            return;
        }

        if (flying <= 5 && recentFlying(70L)) {
            samples.addLast(flying);
        }

        if (samples.size() >= 250) {
            int outliers = getOutliers(samples);
            int w = distributionW(samples);
            double kurtosis = sampleKurtosis(samples);
            double ratio = distributionRatio(samples);
            double std = sampleStd(samples);
            double product = product(samples) * Math.pow(2.0, -10.0);
            double cps = 20.0 / mean(samples);

            if (cps > 8.5 && outliers <= 1 && w > 7
                    && product > 1E30 && product < 1E80
                    && kurtosis < 0.5 && ratio > 10
                    && std > 0.4 && std < 1.0) {
                if (++violations > 3) {
                    fail("* No outliers"
                            + " std:" + formatDouble(std, 2)
                            + " w:" + w
                            + " ku:" + formatDouble(kurtosis, 2)
                            + " rat:" + formatDouble(ratio, 2)
                            + " o:" + outliers);
                }
            } else {
                violations = Math.max(violations - 0.25, 0.0);
            }

            samples.clear();
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        samples.clear();
    }
}
