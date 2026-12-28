package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksT extends AutoClickerCheck {

    private final Deque<Integer> delays = new ArrayDeque<>();
    private final Deque<Double> samples = new ArrayDeque<>();

    public ClicksT() {
        super("T", 3, CheckStatus.Experimental);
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

        if (delays.size() >= 60) {
            double skewness = sampleSkewness(delays);
            samples.addLast(skewness);

            if (samples.size() >= 30) {
                double averageSkewness = mean(samples);
                double stdSkewness = sampleStd(samples);

                if (averageSkewness < 0.0 && stdSkewness < 2.0 && getCps() > 8) {
                    if (increase(1.0) > 2.0) {
                        fail("* Bad randomization"
                                + " std:" + formatDouble(stdSkewness, 3)
                                + " avg:" + formatDouble(averageSkewness, 3)
                                + " cps:" + getCps());
                    }
                } else {
                    decrease(0.75);
                }
                samples.removeFirst();
            }
            delays.clear();
        }
        delay = 0;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        delays.clear();
        samples.clear();
    }
}
