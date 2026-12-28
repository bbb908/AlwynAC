package me.bbb908.alwyn.Checks.impl.Clicks;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import me.bbb908.alwyn.Checks.CheckStatus;

public class ClicksN extends ClickerCheck {

    private boolean dug;
    private long lastSwingTime;
    private int buffer;

    public ClicksN() {
        super("N", 2, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() == PacketType.Play.Client.PLAYER_DIGGING) {
            if (isCreative() || isSpectator()) {
                return;
            }

            WrapperPlayClientPlayerDigging packet = new WrapperPlayClientPlayerDigging(event);
            DiggingAction action = packet.getAction();
            if (action == null) {
                return;
            }

            if (action == DiggingAction.FINISHED_DIGGING) {
                dug = true;
            } else if (action == DiggingAction.CANCELLED_DIGGING) {
                if (dug) {
                    if (++buffer > 9) {
                        addViolation(5, "abort after completed dig without swing (buffer:" + buffer + ")");
                    }
                } else {
                    buffer = Math.max(buffer - 3, 0);
                }
            }
            return;
        }

        if (event.getPacketType() == PacketType.Play.Client.ANIMATION) {
            if (!isMainHandSwing(event)) {
                return;
            }
            long now = System.currentTimeMillis();
            if (now - lastSwingTime < 10L) {
                buffer = 0;
            }
            lastSwingTime = now;
            dug = false;
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        dug = false;
        lastSwingTime = 0L;
        buffer = 0;
    }
}
