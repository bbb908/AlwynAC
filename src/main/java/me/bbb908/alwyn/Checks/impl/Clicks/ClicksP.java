package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksP extends AutoClickerCheck {

    private final Deque<Integer> delays = new ArrayDeque<>();

    public ClicksP() {
        super("P", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (!canClick()) {
            return;
        }

        if (delay < 10 && recentFlying(70L)) {
            delays.addLast(delay);
        }

        if (delays.size() == 800) {
            int outliers = getOutliers(delays);
            double cps = 20.0 / mean(delays);

            if (outliers <= 5) {
                if (++violations > 1) {
                    fail("* Low outliers"
                            + " o:" + outliers
                            + " cps:" + formatDouble(cps, 2));
                }
            } else {
                violations = Math.max(violations - 0.5, 0.0);
            }
            delays.clear();
        }
    }

    @Override
    protected void onTick(long nowMs, int protocol, boolean newerThan8, long sinceLastFlyingMs) {
        if (getProfile().isUsingItem()) {
            delay = 0;
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        delays.clear();
    }
}
