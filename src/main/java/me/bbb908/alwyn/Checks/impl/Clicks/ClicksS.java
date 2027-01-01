package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksS extends AutoClickerCheck {

    private final Deque<Integer> delays = new ArrayDeque<>();

    public ClicksS() {
        super("S", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onAttack(long nowMs, long sinceLastFlyingMs, boolean modern) {
        boolean valid = canClick() && digStartOlderThan(nowMs, 5);
        if (!valid) {
            return;
        }

        if (delay <= 5 && delay > 0) {
            delays.addLast(delay);
        }

        if (delays.size() == 40) {
            double average = mean(delays);
            double std = populationStd(delays);

            if (average <= 2.0 && std < 0.15 && getCps() > 8) {
                if (++violations > 10) {
                    fail("* No randomization"
                            + " std:" + formatDouble(std, 3)
                            + " avg:" + formatDouble(average, 2)
                            + " cps:" + getCps());
                    decrease(violations);
                }
            } else {
                decrease(violations);
            }

            delays.removeFirst();
        }
        delay = 0;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        delays.clear();
    }
}
