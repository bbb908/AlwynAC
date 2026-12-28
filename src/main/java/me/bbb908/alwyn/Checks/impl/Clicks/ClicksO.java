package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksO extends AutoClickerCheck {

    private final Deque<Integer> samples = new ArrayDeque<>();

    public ClicksO() {
        super("O", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (!canClick()) {
            return;
        }

        if (flying < 10 && recentFlying(70L)) {
            samples.addLast(flying);
        }

        if (samples.size() == 500) {
            double kurtosis = sampleKurtosis(samples);
            double skewness = sampleSkewness(samples);
            double std = sampleStd(samples);

            if (skewness < 0.2 && kurtosis < 0.0 && std < 0.7) {
                if (++violations > 2) {
                    fail("* Weird click pattern"
                            + " ku:" + formatDouble(kurtosis, 2)
                            + " sk:" + formatDouble(skewness, 2)
                            + " std:" + formatDouble(std, 2));
                }
            } else {
                violations = Math.max(violations - 0.5, 0.0);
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
