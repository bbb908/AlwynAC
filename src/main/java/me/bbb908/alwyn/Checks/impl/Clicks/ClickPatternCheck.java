package me.bbb908.alwyn.Checks.impl.Clicks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import me.bbb908.alwyn.Checks.CheckStatus;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

public abstract class ClickPatternCheck extends ClickerCheck {

    protected static final long BUFFER_TIMEOUT = 4000L;
    protected static final long RECENT_BREAK_TIMEOUT = 3000L;

    private boolean breakingBlock;
    private long lastBreak;

    protected ClickPatternCheck(String checkClass, int maxFlags, CheckStatus status) {
        super(checkClass, maxFlags, status);
    }

    @Override
    public final void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_DIGGING) {
            updateDigState(event);
            return;
        }
        if (event.getPacketType() != PacketType.Play.Client.ANIMATION) {
            return;
        }
        if (!isMainHandSwing(event)) {
            return;
        }
        onSwing(System.currentTimeMillis());
    }

    private void updateDigState(PacketReceiveEvent event) {
        WrapperPlayClientPlayerDigging packet = new WrapperPlayClientPlayerDigging(event);
        DiggingAction action = packet.getAction();
        if (action == null) {
            return;
        }

        long now = System.currentTimeMillis();
        if (action == DiggingAction.START_DIGGING) {
            if (isCreative()) {
                breakingBlock = false;
                lastBreak = now;
            } else {
                breakingBlock = true;
            }
        } else if (action == DiggingAction.CANCELLED_DIGGING || action == DiggingAction.FINISHED_DIGGING) {
            breakingBlock = false;
            lastBreak = now;
        }
    }

    protected boolean shouldResetSample(long now, long swingDifference) {
        return swingDifference > BUFFER_TIMEOUT
                || breakingBlock
                || now - lastBreak < RECENT_BREAK_TIMEOUT
                || getProfile().isRecentlyPlacing(now)
                || isHoldingFishingRod();
    }

    private boolean isHoldingFishingRod() {
        ItemStack hand = getProfile().getPlayer().getInventory().getItemInMainHand();
        return hand != null && hand.getType() == Material.FISHING_ROD;
    }

    protected abstract void onSwing(long now);

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        breakingBlock = false;
        lastBreak = 0L;
    }
}
