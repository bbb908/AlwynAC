package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksU extends AutoClickerCheck {

    private final Deque<Integer> samples = new ArrayDeque<>();

    public ClicksU() {
        super("U", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (flying < 8 && canClick() && recentFlying(70L)) {
            samples.addLast(flying);
        }

        if (samples.size() == 500) {
            double std = populationStd(samples);
            double cps = 20.0 / mean(samples);
            double semiVar = semiVariance(samples);
            double divided = std == 0.0 ? Double.NaN : semiVar / std;

            if (cps > 8 && divided < 0.06 && std < 0.75) {
                if (increase(1.0) > 1.0) {
                    fail("* Low variation"
                            + " std:" + formatDouble(std, 3)
                            + " div:" + formatDouble(divided, 4)
                            + " semiv:" + formatDouble(semiVar, 3)
                            + " cps:" + formatDouble(cps, 2));
                }
            } else {
                decrease(0.25);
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
