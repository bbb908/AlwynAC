package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksY extends AutoClickerCheck {

    private final Deque<Integer> delays = new ArrayDeque<>();

    private long lastAttackTick = -1L;

    public ClicksY() {
        super("Y", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onAttack(long nowMs, long sinceLastFlyingMs, boolean modern) {
        if (lastAttackTick >= 0L) {
            long attackDelay = totalTicks - lastAttackTick;
            if (attackDelay >= 5 && attackDelay <= 25) {
                delays.addLast((int) attackDelay);

                if (delays.size() == 50) {
                    double std = populationStd(delays);
                    if (std <= 1.5) {
                        fail("* Attack analysis r:" + formatDouble(std, 3));
                    }
                    delays.clear();
                }
            }
        }

        lastAttackTick = totalTicks;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        delays.clear();
        lastAttackTick = -1L;
    }
}
