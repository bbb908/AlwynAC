package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.ScaffoldingUtil;
import org.bukkit.block.Block;

public class ScaffoldTiming extends Check {
    public ScaffoldTiming() {
        super("Scaffold","Timing", CheckType.Scaffold, 5, CheckStatus.Active);
    }

    int blocks = 0;
    int failedAttempts = 0;
    long lastCheck = 0;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (!(event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT)) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);

        if (packet.getFace() == BlockFace.DOWN) return;

        if (packet.getFace() == BlockFace.OTHER || packet.getFace() == BlockFace.UP) {
            failedAttempts++;
        }

        if (ScaffoldingUtil.isCheckable(packet,getProfile())) {

            blocks++;

            if (System.currentTimeMillis() - lastCheck >= 1000) {

                /*
                getProfile().getPlayer().sendMessage("** Scaffold Check Debug **");
                getProfile().getPlayer().sendMessage("Failed attempts: "+failedAttempts);
                getProfile().getPlayer().sendMessage("Blocks Placed: "+blocks);
                getProfile().getPlayer().sendMessage("Placed-Failed Ratio: "+(blocks/(failedAttempts+blocks)));
                 */

                if (blocks > 4 && (blocks/(failedAttempts+blocks)) == 1) {
                    if (increaseBuffer(1) >= 2) {
                        flag("Perfect timing. Blocks: "+blocks+" Failed: "+failedAttempts);
                    }
                } else resetBuffer();

                failedAttempts = 0;
                blocks = 0;
                lastCheck = System.currentTimeMillis();
            }

        }

    }

}