package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.ScaffoldingUtil;

public class ScaffoldFlick extends Check {
    public ScaffoldFlick() {
        super("Scaffold", "Flick", CheckType.Scaffold, 5, CheckStatus.Active);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) return;

        Profile profile = getProfile();
        if (profile == null) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);

        if (ScaffoldingUtil.isUsableItem(packet, profile)
                || profile.getMovementPacker().hasTeleportedRecently()
                || !ScaffoldingUtil.isNotGroundBridging(profile)) {
            return;
        }

        MovementPacker movement = profile.getMovementPacker();
        RotationPacker rotation = profile.getRotationPacker();

        if (rotation.deltaPitch > 15 && rotation.deltaYaw == 0 && movement.deltaXZ > 0.2) {
            if (increaseBuffer(1) > 4) {
                flag("* Weird stuff" +
                        "\n * deltaPitch: " + rotation.deltaPitch +
                        "\n * deltaXZ: " + movement.deltaXZ);
            }
        } else {
            decreaseBuffer(0.25);
        }
    }
}
