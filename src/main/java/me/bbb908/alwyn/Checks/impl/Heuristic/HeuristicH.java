package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.Math.Collection;
import me.bbb908.alwyn.Util.Math.MathUtil;

import java.util.ArrayList;
import java.util.List;

public class HeuristicH extends Check {
    public HeuristicH() {
        super("Aim","H",
                CheckType.Heuristic, 10, CheckStatus.Experimental);
    }

    Collection rots = new Collection(50,true);

    long lastHitNano = 0;
    RotationPacker aimHandler = null;
    MovementPacker movementHandler = null;

    List<Double> weightList = new ArrayList<>();

    int outBuffer = 0;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (aimHandler == null) aimHandler = getProfile().getRotationPacker();
        if (movementHandler == null) movementHandler = getProfile().getMovementPacker();

        if (event.getTimestamp()-lastHitNano <= 500) {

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

                double weightedValue = rPitch/avgPitch;

                weightList.add(weightedValue);

                if (weightList.size() >= 10) {
                    MathUtil.IQRInfo iqrInfo = MathUtil.calculateIQRInfo(weightList);

                    if (iqrInfo == null) {
                        weightList.clear();
                        rots.clear();
                        return;
                    }

                    double lowerFence = iqrInfo.q1 - (1.5*iqrInfo.IQR);
                    double upperFence = iqrInfo.q3 + (1.5*iqrInfo.IQR);

                    int outliers = 0;

                    for (double currentWeighted : weightList) {
                        if (currentWeighted < lowerFence) outliers++;
                        if (currentWeighted > upperFence) outliers++;
                    }

                    if (outliers >= 1) {
                        if ((outBuffer++) >= 3) {
                            //flag("Weighted Analysis :: Outliers: "+outliers+" LF: "+lowerFence+" UF: "+upperFence+" IQR: "+iqrInfo.IQR);
                        }
                    } else outBuffer = 0;

                    if (iqrInfo.IQR >= 1) {
                        if (increaseBuffer(1) >= 3) {
                            //flag("Weighted Analysis :: Outliers: "+outliers+" LF: "+lowerFence+" UF: "+upperFence+" IQR: "+iqrInfo.IQR);
                        }
                    } else resetBuffer();

                    weightList.clear();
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
        weightList.clear();
        outBuffer = 0;
    }

}