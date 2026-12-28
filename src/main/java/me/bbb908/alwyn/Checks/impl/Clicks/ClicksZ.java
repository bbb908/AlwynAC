package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksZ extends AutoClickerCheck {

    private final Deque<Integer> samples = new ArrayDeque<>();
    private double lastStd;

    public ClicksZ() {
        super("Z", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (!canClick() || !digStartOlderThan(nowMs, 5)) {
            return;
        }

        if (flying < 10 && recentFlying(70L)) {
            samples.addLast(flying);
        }

        if (samples.size() == 300) {
            int outliers = getOutliers(samples);
            double cps = 20.0 / mean(samples);
            double std = sampleStd(samples);
            double kurtosis = sampleKurtosis(samples);
            double skewness = sampleSkewness(samples);

            if (kurtosis < 0.0 && skewness < -0.5 && outliers <= 3) {
                fail("* Weird randomization"
                        + " std:" + formatDouble(std, 3)
                        + " sk:" + formatDouble(skewness, 3)
                        + " o:" + outliers
                        + " ku:" + formatDouble(kurtosis, 3)
                        + " cps:" + formatDouble(cps, 2));
            }

            samples.clear();
            lastStd = std;
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        samples.clear();
        lastStd = 0.0;
    }
}
