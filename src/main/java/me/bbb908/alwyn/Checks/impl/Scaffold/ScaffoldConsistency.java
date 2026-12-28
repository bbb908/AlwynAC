package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.ScaffoldingUtil;

public class ScaffoldConsistency extends Check {
    public ScaffoldConsistency() {
        super("Scaffold","Consistency", CheckType.Scaffold, 5, CheckStatus.Active);
    }

    long lastPlace = (long) -9e9;
    long lastDiff = (long) -9e9;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (event.getPacketType() != PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);

        if (packet.getFace() == BlockFace.DOWN || packet.getFace() == BlockFace.UP) return;

        if (ScaffoldingUtil.isCheckable(packet,getProfile())) {

            long currentNano = event.getTimestamp();

            if (lastPlace != -9e9) {

                long diff = Math.abs(currentNano - lastPlace);

                if (lastDiff != -9e9) {
                    long finalDiff = Math.abs(diff - lastDiff);

                    if (finalDiff < 10) {
                        if (increaseBuffer(1) >= 3) {
                            flag("Consistent placing. Differentiation: "+finalDiff);
                            mitigateBlockPlacement(500);
                        }
                    } else resetBuffer();
                }

                lastDiff = diff;

            }

            lastPlace = currentNano;

        }

    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lastPlace = (long) -9e9;
        lastDiff = (long) -9e9;
    }

}