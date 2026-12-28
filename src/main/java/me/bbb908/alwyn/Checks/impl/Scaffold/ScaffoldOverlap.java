package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.ScaffoldingUtil;

public class ScaffoldOverlap extends Check {
    public ScaffoldOverlap() {
        super("Scaffold", "Overlap", CheckType.Scaffold, 5, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) return;

        Profile profile = getProfile();
        if (profile == null) return;

        MovementPacker.MoveData location = profile.getMovementPacker().currentPosition;
        if (location == null) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);
        Vector3i pos = ScaffoldingUtil.getPlacedBlockPosition(packet);

        if ((pos.x != -1 && (pos.y != 255 || pos.y != -1) && pos.z != -1)
                && !profile.isUsingItem() && profile.isPlacing()) {

            double ydiff = pos.y - location.y;

            boolean invalidX = pos.x == location.x;
            boolean invalidY = ydiff > 0.0 && ydiff < 1;
            boolean invalidZ = pos.z == location.z;

            if (invalidX && invalidY && invalidZ
                    && !ScaffoldingUtil.isOnClimbable(profile)
                    && !ScaffoldingUtil.isNearClimbable(profile)) {
                flag("* Placing block inside\n * blockY: " + pos.y + "\n * playerY: " + location.y);
            }
        }
    }
}
