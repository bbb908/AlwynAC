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
import me.bbb908.alwyn.Util.Math.MathUtil;
import me.bbb908.alwyn.Util.ScaffoldingUtil;

public class ScaffoldRepetition extends Check {
    private double lastDeltaPitch;

    public ScaffoldRepetition() {
        super("Scaffold", "Repetition", CheckType.Scaffold, 5, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (event.getPacketType() != PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) return;

        Profile profile = getProfile();
        if (profile == null) return;

        WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);
        if (ScaffoldingUtil.isUsableItem(packet, profile)) return;

        MovementPacker movement = profile.getMovementPacker();
        MovementPacker.MoveData location = movement.currentPosition;
        if (location == null) return;

        RotationPacker rotation = profile.getRotationPacker();

        boolean validY = MathUtil.isNearlySame(location.y,
                ScaffoldingUtil.getPlacedBlockPosition(packet).getY(), 2);

        if (rotation.deltaPitch == lastDeltaPitch && rotation.deltaYaw == 0
                && movement.deltaXZ > 0.21 && rotation.deltaPitch > 1
                && validY) {
            if (increaseBuffer(1) > 35) {
                flag("* Weird stuff" +
                        "\n * deltaPitch: " + rotation.deltaPitch +
                        "\n * deltaXZ: " + movement.deltaXZ);
            }
        } else {
            decreaseBuffer(0.35);
        }

        lastDeltaPitch = rotation.deltaPitch;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lastDeltaPitch = 0;
    }
}
