package me.bbb908.alwyn.Checks.impl.Clicks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayDeque;
import java.util.Deque;

public abstract class AutoClickerCheck extends ClickerCheck {

    protected int flying;
    protected int delay;
    protected long totalTicks;
    protected long lastFlyingNanos;
    protected long sinceLastFlyingMs = Long.MAX_VALUE;
    protected boolean newerThan8;
    protected double violations;
    protected int lastAttackedEntityId = -1;

    private final Deque<Long> recentClickTicks = new ArrayDeque<>();

    protected AutoClickerCheck(String suffix, int maxFlags, CheckStatus status) {
        super(suffix, maxFlags, status);
    }

    @Override
    public final void processPacket(PacketReceiveEvent event) {
        long nowNanos = System.nanoTime();
        long nowMs = System.currentTimeMillis();
        int protocol = protocolOf(event);
        boolean modern = protocol > PROTOCOL_1_8;

        if (event.getPacketType() == PacketType.Play.Client.ANIMATION) {
            if (!isMainHandSwing(event)) {
                return;
            }
            sinceLastFlyingMs = lastFlyingNanos == 0L
                    ? Long.MAX_VALUE
                    : (nowNanos - lastFlyingNanos) / 1_000_000L;
            newerThan8 = modern;
            pruneRecentClicks();
            if (canClick() && (!modern || sinceLastFlyingMs <= 60L)) {
                recentClickTicks.addLast(totalTicks);
            }
            onSwing(nowMs, sinceLastFlyingMs, modern);
            flying = 0;
            delay = 0;
            return;
        }

        if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity interact = new WrapperPlayClientInteractEntity(event);
            if (interact.getAction() != WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
                return;
            }
            lastAttackedEntityId = interact.getEntityId();
            sinceLastFlyingMs = lastFlyingNanos == 0L
                    ? Long.MAX_VALUE
                    : (nowNanos - lastFlyingNanos) / 1_000_000L;
            newerThan8 = modern;
            pruneRecentClicks();
            onAttack(nowMs, sinceLastFlyingMs, modern);
            return;
        }

        if (isClientTick(event, protocol)) {
            sinceLastFlyingMs = lastFlyingNanos == 0L
                    ? Long.MAX_VALUE
                    : (nowNanos - lastFlyingNanos) / 1_000_000L;
            lastFlyingNanos = nowNanos;
            newerThan8 = modern;
            flying++;
            delay++;
            totalTicks++;
            pruneRecentClicks();
            onTick(nowMs, protocol, modern, sinceLastFlyingMs);
        }
    }

    protected int getCps() {
        pruneRecentClicks();
        return recentClickTicks.size();
    }

    private void pruneRecentClicks() {
        while (!recentClickTicks.isEmpty() && totalTicks - recentClickTicks.peekFirst() >= 20L) {
            recentClickTicks.removeFirst();
        }
    }

    protected void onSwing(long nowMs, long sinceLastFlyingMs, boolean newerThan8) {
    }

    protected void onAttack(long nowMs, long sinceLastFlyingMs, boolean newerThan8) {
    }

    protected void onTick(long nowMs, int protocol, boolean newerThan8, long sinceLastFlyingMs) {
    }

    protected boolean canClick() {
        if (isSpectator()) {
            return false;
        }
        return !getProfile().isHasDig()
                && !getProfile().isPlacing()
                && !getProfile().isUsingItem();
    }

    protected boolean recentFlying(long maxMs) {
        return !newerThan8 || sinceLastFlyingMs <= maxMs;
    }

    protected boolean digStartOlderThan(long nowMs, int ticks) {
        long lastStart = getProfile().getLastDigStart();
        return lastStart == 0L || nowMs - lastStart > ticks * 50L;
    }

    protected boolean fail(String verbose) {
        flag(verbose);
        return true;
    }

    protected double increase(double amount) {
        violations += amount;
        return violations;
    }

    protected void decrease(double amount) {
        violations = Math.max(0.0, violations - amount);
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        flying = 0;
        delay = 0;
        totalTicks = 0L;
        lastFlyingNanos = 0L;
        sinceLastFlyingMs = Long.MAX_VALUE;
        newerThan8 = false;
        violations = 0.0;
        lastAttackedEntityId = -1;
        recentClickTicks.clear();
    }
}
