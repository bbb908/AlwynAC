package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.Util.ScaffoldingUtil;
import org.bukkit.Location;
import org.bukkit.block.Block;

public class ScaffoldConstant extends Check {
    public ScaffoldConstant() {
        super("Scaffold","Constant", CheckType.Scaffold, 5, CheckStatus.Active);
    }

    double lastDist = 0;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (!(event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT)) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);
        if (packet.getFace() == BlockFace.UP || packet.getFace() == BlockFace.DOWN) return;

        if (ScaffoldingUtil.isCheckable(packet,getProfile())) {

            double dist =
                    getProfile().getMovementPacker().currentPosition.getDistance(
                    new MovementPacker.MoveData(
                            packet.getBlockPosition().x,
                            packet.getBlockPosition().y,
                            packet.getBlockPosition().z,
                            true
                    ),false);

            if (dist == lastDist && getProfile().getMovementPacker().deltaXZ >= 0.1) {
                if (increaseBuffer(1) >= 2) {
                    flag("Constant: " + dist);
                }
            } else resetBuffer();

            lastDist = dist;

        }

    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lastDist = 0;
    }
}