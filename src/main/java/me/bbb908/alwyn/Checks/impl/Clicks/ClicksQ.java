package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksQ extends AutoClickerCheck {

    private final Deque<Integer> samples = new ArrayDeque<>();
    private double lastStd;
    private double lastFullStd;
    private boolean lastSet;

    public ClicksQ() {
        super("Q", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (!canClick()) {
            return;
        }

        if (flying < 10) {
            samples.addLast(flying);
        }

        if (!lastSet && samples.size() == 500) {
            lastStd = sampleStd(samples);
            lastSet = true;
        }

        if (samples.size() == 1000) {
            int outliers = getOutliers(samples);
            double std = sampleStd(samples);
            double kurtosis = sampleKurtosis(samples);
            double sddFull = Math.abs(std - lastFullStd);
            double sdd = Math.abs(std - lastStd);
            double cps = 20.0 / mean(samples);

            boolean strictVariant = std < 0.8 && kurtosis < 0.5
                    && sddFull < 0.04 && outliers <= 6;
            boolean lowStdVariant = std < 0.65 && sdd < 0.1;
            boolean constrainedVariant = std < 0.75 && sdd < 0.1
                    && outliers <= 30 && kurtosis < 0.4;

            if (strictVariant || lowStdVariant || constrainedVariant) {
                if (++violations > 1) {
                    fail("* Standard consistency"
                            + " std/d:" + formatDouble(std, 3) + "/" + formatDouble(sdd, 3)
                            + " o:" + outliers
                            + " cps:" + formatDouble(cps, 2));
                }
            } else {
                decrease(0.25);
            }

            samples.clear();
            lastFullStd = std;
            lastStd = std;
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        samples.clear();
        lastStd = 0.0;
        lastFullStd = 0.0;
        lastSet = false;
    }
}
