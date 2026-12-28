package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

public class ClicksX extends AutoClickerCheck {

    private final Deque<Integer> delays = new ArrayDeque<>();
    private final Deque<Integer> oscillations = new ArrayDeque<>();

    public ClicksX() {
        super("X", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        boolean valid = canClick() && digStartOlderThan(nowMs, 4);

        if (delay < 10 && valid && recentFlying(70L)) {
            delays.addLast(delay);
        }

        if (delays.size() == 50) {
            int oscillation = (int) oscillation(delays);
            oscillations.addLast(oscillation);

            if (oscillations.size() == 8) {
                double stdo = populationStd(oscillations);
                double cps = 20.0 / mean(delays);

                if (cps > 6.5 && stdo < 0.3) {
                    fail(String.format(Locale.ROOT, "C %.2f STDO %.2f", cps, stdo));
                }
                oscillations.clear();
            }
            delays.clear();
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        delays.clear();
        oscillations.clear();
    }
}
