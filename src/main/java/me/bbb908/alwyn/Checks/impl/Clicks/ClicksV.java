package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksV extends AutoClickerCheck {

    private final Deque<Integer> samples = new ArrayDeque<>();

    public ClicksV() {
        super("V", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (!canClick() || !digStartOlderThan(nowMs, 5)) {
            return;
        }

        if (flying <= 5 && recentFlying(70L)) {
            samples.addLast(flying);
        }

        if (samples.size() == 300) {
            double averageDifference = averageDifference(samples);
            double cps = 20.0 / mean(samples);
            double std = sampleStd(samples);
            double kurtosis = sampleKurtosis(samples);

            if (kurtosis < 0.0 && averageDifference > 0.55 && averageDifference <= 1.0) {
                if (increase(Math.abs(kurtosis)) > 1.0) {
                    fail("* Generic"
                            + " std:" + formatDouble(std, 3)
                            + " ad:" + formatDouble(averageDifference, 3)
                            + " ku:" + formatDouble(kurtosis, 3)
                            + " cps:" + formatDouble(cps, 2));
                }
            } else {
                decrease(0.15);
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
