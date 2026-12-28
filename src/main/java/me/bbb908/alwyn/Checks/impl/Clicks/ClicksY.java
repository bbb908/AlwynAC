package me.bbb908.alwyn.Checks.impl.Clicks;

import me.bbb908.alwyn.Checks.CheckStatus;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.Deque;

public class ClicksY extends AutoClickerCheck {

    private final Deque<Integer> delays = new ArrayDeque<>();

    private int attacks;
    private int swings;
    private int swingsNearEntity;
    private long lastAttackTick = -1L;
    private boolean nearEntity;
    private double lastTargetX;
    private double lastTargetZ;
    private boolean hasTargetPosition;

    public ClicksY() {
        super("Y", 3, CheckStatus.Experimental);
    }

    @Override
    protected void onAttack(long nowMs, long sinceLastFlyingMs, boolean modern) {
        ++attacks;

        if (lastAttackTick >= 0L) {
            long attackDelay = totalTicks - lastAttackTick;
            if (attackDelay >= 5 && attackDelay <= 25 && nearEntity) {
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
    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean modern) {
        ++swings;

        if (nearEntity) {
            ++swingsNearEntity;
        }

        if (swingsNearEntity == 50) {
            double ratioAttacks = swings == 0 ? 0.0 : (double) attacks / swings;
            double ratioSwings = swings == 0 ? 0.0 : (double) swingsNearEntity / swings;

            if (ratioAttacks >= 0.75 && ratioSwings > 0.9) {
                fail("* Attack analysis"
                        + " r:" + formatDouble(ratioAttacks, 3) + "/" + formatDouble(ratioSwings, 3)
                        + " a/s/es:" + attacks + "/" + swings + "/" + swingsNearEntity);
            }

            attacks = 0;
            swings = 0;
            swingsNearEntity = 0;
            nearEntity = false;
        }
    }

    @Override
    protected void onTick(long nowMs, int protocol, boolean newerThan8, long sinceLastFlyingMs) {
        checkEntity();
    }

    private void checkEntity() {
        if (lastAttackTick < 0L || totalTicks - lastAttackTick > 1L || lastAttackedEntityId < 0) {
            nearEntity = false;
            return;
        }

        Player player = getProfile().getPlayer();
        if (player == null) {
            nearEntity = false;
            return;
        }

        Entity target = null;
        for (Entity entity : player.getNearbyEntities(8.0, 8.0, 8.0)) {
            if (entity.getEntityId() == lastAttackedEntityId) {
                target = entity;
                break;
            }
        }

        if (!(target instanceof Player)) {
            nearEntity = false;
            return;
        }

        double targetX = target.getLocation().getX();
        double targetZ = target.getLocation().getZ();
        double distance = Math.hypot(targetX - player.getLocation().getX(),
                targetZ - player.getLocation().getZ());
        boolean moved = getProfile().getMovementPacker().deltaXZ >= 0.08;
        boolean targetMoved = !hasTargetPosition
                || (Math.abs(targetX - lastTargetX) >= 0.0325 && Math.abs(targetZ - lastTargetZ) >= 0.0325);

        nearEntity = distance <= 3.2 && moved && targetMoved;

        lastTargetX = targetX;
        lastTargetZ = targetZ;
        hasTargetPosition = true;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        delays.clear();
        attacks = 0;
        swings = 0;
        swingsNearEntity = 0;
        lastAttackTick = -1L;
        nearEntity = false;
        lastTargetX = 0.0;
        lastTargetZ = 0.0;
        hasTargetPosition = false;
    }
}
