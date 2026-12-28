package me.bbb908.alwyn.Checks.impl.Clicks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import me.bbb908.alwyn.Checks.CheckStatus;

import java.util.ArrayList;
import java.util.List;

public abstract class ClickTickAlignedCheck extends ClickerCheck {

    protected static final int HISTORY_LENGTH = 40;

    public enum TickAction {
        NOTHING,
        CLICK,
        ATTACK,
        PLACE
    }

    protected final List<TickAction> tickActions = new ArrayList<>(HISTORY_LENGTH);
    protected final List<Integer> tickIntensity = new ArrayList<>(HISTORY_LENGTH);
    protected final List<Boolean> inBlockBreak = new ArrayList<>(HISTORY_LENGTH);

    protected boolean breakingBlock;

    private boolean pendingBreakState;
    private boolean inBreakProcess;

    private int clicks;
    private int attacks;
    private int places;
    private int blockPlaces;
    private int tickCount;

    protected ClickTickAlignedCheck(String checkClass, int maxFlags, CheckStatus status) {
        super(checkClass, maxFlags, status);
        for (int i = 0; i < HISTORY_LENGTH; i++) {
            tickActions.add(TickAction.NOTHING);
            tickIntensity.add(0);
            inBlockBreak.add(false);
        }
    }

    @Override
    public final void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Play.Client.ANIMATION) {
            if (!isMainHandSwing(event)) {
                return;
            }
            clicks++;
            onArmSwing(System.currentTimeMillis());
            return;
        }

        if (isAttackPacket(event)) {
            if (!isSpectator()) {
                attacks++;
            }
            return;
        }

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_DIGGING) {
            handleDigging(event);
            return;
        }

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            blockPlaces++;
            return;
        }

        int protocol = protocolOf(event);
        if (!isClientTick(event, protocol)) {
            return;
        }

        capturePendingBreakState();

        TickAction action = TickAction.NOTHING;
        int intensity = 0;
        if (clicks > 0) {
            action = TickAction.CLICK;
            intensity = clicks;
        }
        if (attacks > 0) {
            action = TickAction.ATTACK;
            intensity = attacks;
        } else if (blockPlaces > 0) {
            action = TickAction.PLACE;
            intensity = blockPlaces;
        } else if (places > 0) {
            action = TickAction.PLACE;
            intensity = places;
        }

        append(action, intensity);
        attacks = 0;
        clicks = 0;
        places = 0;
        blockPlaces = 0;
        tickCount++;

        if (tickCount % HISTORY_LENGTH == 0) {
            analyzeClicks();
        }
    }

    private void handleDigging(PacketReceiveEvent event) {
        capturePendingBreakState();

        WrapperPlayClientPlayerDigging packet = new WrapperPlayClientPlayerDigging(event);
        DiggingAction action = packet.getAction();
        if (action == null) {
            return;
        }
        if (action == DiggingAction.DROP_ITEM && isMainHandEmpty()) {
            return;
        }

        places++;
        pendingBreakState = true;

        if (action == DiggingAction.START_DIGGING) {
            inBreakProcess = !isCreative();
        } else if (action == DiggingAction.CANCELLED_DIGGING || action == DiggingAction.FINISHED_DIGGING) {
            inBreakProcess = false;
        }
    }

    private void capturePendingBreakState() {
        if (pendingBreakState) {
            breakingBlock = inBreakProcess;
            pendingBreakState = false;
        }
    }

    private void append(TickAction action, int intensity) {
        if (action == TickAction.NOTHING) {
            breakingBlock = false;
        }
        inBlockBreak.remove(0);
        inBlockBreak.add(breakingBlock);
        tickActions.remove(0);
        tickActions.add(action);
        tickIntensity.remove(0);
        tickIntensity.add(intensity);
    }

    protected abstract void analyzeClicks();

    protected void onArmSwing(long now) {
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        for (int i = 0; i < HISTORY_LENGTH; i++) {
            tickActions.set(i, TickAction.NOTHING);
            tickIntensity.set(i, 0);
            inBlockBreak.set(i, false);
        }
        breakingBlock = false;
        pendingBreakState = false;
        inBreakProcess = false;
        clicks = 0;
        attacks = 0;
        places = 0;
        blockPlaces = 0;
        tickCount = 0;
    }
}
