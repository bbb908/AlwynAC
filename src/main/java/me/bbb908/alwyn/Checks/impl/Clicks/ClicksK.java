package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.PlayerData.Profile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class ClicksK extends ClickTickAlignedCheck {

    private final Deque<Double> instantDelays = new ArrayDeque<>();
    private long lastSwingNanos;
    private int instantVl;

    public ClicksK() {
        super("K", 2, CheckStatus.Experimental);
    }

    @Override
    protected void onArmSwing(long now) {
        Profile profile = getProfile();
        long nowNanos = System.nanoTime();
        boolean exempt = isSpectator()
                || profile.isDiggingBlock()
                || now - profile.getLastDigEnd() < 250L
                || profile.isRecentlyPlacing(now);
        if (exempt) {
            instantDelays.clear();
            lastSwingNanos = nowNanos;
            return;
        }
        if (lastSwingNanos == 0L) {
            lastSwingNanos = nowNanos;
            return;
        }

        double delayMs = (nowNanos - lastSwingNanos) / 1_000_000.0;
        lastSwingNanos = nowNanos;
        if (delayMs < 0.0 || delayMs > 500.0) {
            instantDelays.clear();
            return;
        }

        instantDelays.addLast(delayMs);
        while (instantDelays.size() > 20) {
            instantDelays.removeFirst();
        }
        if (instantDelays.size() < 20) {
            return;
        }

        int instant = 0;
        for (double sample : instantDelays) {
            if (sample <= 1.0) {
                instant++;
            }
        }

        if (instant >= 6) {
            if (++instantVl > 1) {
                addViolation(5, "multiple swings within 1ms (" + instant + "/20)");
            }
        } else if (instantVl > 0) {
            instantVl--;
        }
    }

    @Override
    protected void analyzeClicks() {
        int consecutiveClicks = 0;
        boolean cancel = breakingBlock;

        List<Integer> streaks = new ArrayList<>();
        List<Boolean> doubleClick = new ArrayList<>();
        boolean doubleClickOccurred = false;

        for (int i = 0; i < tickActions.size(); i++) {
            TickAction tickAction = tickActions.get(i);
            if (tickAction == TickAction.ATTACK
                    || (tickAction == TickAction.CLICK && !inBlockBreak.get(i))) {
                consecutiveClicks++;
                if (tickIntensity.get(i) > 1) {
                    doubleClickOccurred = true;
                }
            } else {
                if (consecutiveClicks > 5) {
                    streaks.add(consecutiveClicks);
                    doubleClick.add(doubleClickOccurred);
                    doubleClickOccurred = false;
                }
                consecutiveClicks = 0;
            }

            if (tickAction == TickAction.PLACE) {
                cancel = true;
            }
        }

        int vl = 0;
        boolean anyDoubleClick = false;
        for (int i = 0; i < streaks.size(); i++) {
            int streak = streaks.get(i);
            boolean doubleClicked = doubleClick.get(i);
            vl += streak + (doubleClicked ? -1 : 2);
            if (doubleClicked) {
                anyDoubleClick = true;
            }
        }

        if (!cancel && vl >= 20) {
            addViolation(5, anyDoubleClick
                    ? "click bursts (double clicks)"
                    : "click bursts (single clicks)");
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        instantDelays.clear();
        lastSwingNanos = 0L;
        instantVl = 0;
    }
}
