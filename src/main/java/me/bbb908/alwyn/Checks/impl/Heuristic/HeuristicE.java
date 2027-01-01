package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.Math.Collection;

public class HeuristicE extends Check {
    public HeuristicE() {
        super("Aim","E",
                CheckType.Heuristic, 3, CheckStatus.Experimental);
    }

    Collection rots = new Collection(500,true);

    long lastHitNano = 0;
    RotationPacker aimHandler = null;
    MovementPacker movementHandler = null;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (aimHandler == null) aimHandler = getProfile().getRotationPacker();
        if (movementHandler == null) movementHandler = getProfile().getMovementPacker();

        if (event.getTimestamp()-lastHitNano <= 1500) {

            double deltaRot = Math.abs(Math.abs(Math.abs(aimHandler.deltaPitch)+Math.abs(aimHandler.deltaYaw)) - Math.abs(Math.abs(aimHandler.lastDeltaPitch)+Math.abs(aimHandler.lastDeltaYaw)));
            
            if (event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION) {
                rots.addItem(deltaRot);
            }

            if (event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
                rots.addItem(deltaRot);
            }

        } else {

            if (!rots.getCollectedList().isEmpty()) {

                double avgPitch = rots.getAverage();
                double rPitch = rots.getRange();

                double weightedValue = (rPitch/avgPitch)/((double) aimHandler.sens/35);

                double maxWeighted = 8.5;

                if (PacketEvents.getAPI().getPlayerManager().getClientVersion(getProfile().getPlayer()).isNewerThanOrEquals(ClientVersion.V_26_1)) {
                    maxWeighted = 10; // Idk why but this check falses way more on newer versions
                }

                if (weightedValue >= maxWeighted && movementHandler.deltaXZ > 0.1) {
                    flag("Bad weighted range. WV: "+weightedValue);
                }

                rots.clear();

            }

        }

        if (event.getPacketType() != PacketType.Play.Client.INTERACT_ENTITY) return;

        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);

        if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {

            if (rots.getCollectedList().isEmpty()) {
                lastHitNano = event.getTimestamp();
            }

        }

    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        rots.clear();
        lastHitNano = 0;
        aimHandler = null;
        movementHandler = null;
    }

}