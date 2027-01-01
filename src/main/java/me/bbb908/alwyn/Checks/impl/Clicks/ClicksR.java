package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksR extends AutoClickerCheck {

    private final Deque<Integer> delays = new ArrayDeque<>();
    private int vl;

    public ClicksR() {
        super("R", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (delay <= 5 && canClick() && recentFlying(70L)) {
            delays.addLast(delay);
        }

        if (delays.size() == 27) {
            int max = Integer.MIN_VALUE;
            int min = Integer.MAX_VALUE;
            for (int current : delays) {
                if (current > max) {
                    max = current;
                }
                if (current < min) {
                    min = current;
                }
            }
            int delta = max - min;

            if (delta == 1) {
                if (++vl > 22) {
                    fail("* Impossible large-sample sequence");
                }
            } else if (delta == 2) {
                vl = Math.max(vl - 6, 0);
            } else {
                vl = Math.max(vl - 12, 0);
            }
            delays.clear();
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        delays.clear();
        vl = 0;
    }
}
