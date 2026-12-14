package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.ScaffoldingUtil;
import org.bukkit.Location;
import org.bukkit.block.Block;

public class ScaffoldRots extends Check {
    public ScaffoldRots() {
        super("Scaffold","Rot", CheckType.Scaffold, 5, CheckStatus.Active);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (!(event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT)) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);
        if (packet.getFace() == BlockFace.UP || packet.getFace() == BlockFace.DOWN) return;

        RotationPacker rotationHandler = getProfile().getRotationPacker();

        if (ScaffoldingUtil.isCheckable(packet,getProfile())) {

            if (rotationHandler.deltaYaw > 15) {
                if (increaseBuffer(1) > 2) {
                    flag("DY: "+rotationHandler.deltaYaw);
                    event.setCancelled(true);
                }
                return;
            }

            if (rotationHandler.deltaPitch > 5) {
                if (increaseBuffer(1) > 2) {
                    flag("DP: "+rotationHandler.deltaPitch);
                    event.setCancelled(true);
                }
                return;
            }

            decreaseBuffer(0.2);

        }

    }
}