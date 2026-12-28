package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.ScaffoldingUtil;
import org.bukkit.Location;
import org.bukkit.block.Block;

public class ScaffoldPitch extends Check {
    public ScaffoldPitch() {
        super("Scaffold","Pitch", CheckType.Scaffold,3, CheckStatus.Active);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (!(event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT)) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);
        if (packet.getFace() == BlockFace.UP || packet.getFace() == BlockFace.DOWN) return;

        RotationPacker rotationHandler = getProfile().getRotationPacker();

        if (ScaffoldingUtil.isCheckable(packet,getProfile())) {

            boolean flag = false;

            if (rotationHandler.currentPitch > 88) {
                if (increaseBuffer(1)>=3) {
                    flag("");
                    mitigateBlockPlacement(1000);
                }
                flag=true;
            }

            if (rotationHandler.currentPitch < 45) {
                if (increaseBuffer(1)>=3) {
                    flag("");
                    mitigateBlockPlacement(1000);
                }
                flag=true;
            }

            if (!flag) decreaseBuffer(0.25);

        }

    }
}