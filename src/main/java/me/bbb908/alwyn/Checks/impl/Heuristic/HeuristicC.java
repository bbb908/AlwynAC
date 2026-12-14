package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayList;
import java.util.List;

public class HeuristicC extends Check {
    public HeuristicC() {
        super(
                "Aim",
                "C",
                CheckType.Heuristic,
                3,
                CheckStatus.Active
                );
    }

    List<Double> yawChanges = new ArrayList<>();
    List<Double> pitchChanges = new ArrayList<>();

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (!PacketCategoryUtil.isAttackPacket(event)) return;

        RotationPacker aimHandler = getProfile().getRotationPacker();

        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);

        if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {

            double yawChange = Math.abs(aimHandler.deltaYaw - aimHandler.lastDeltaYaw);
            double pitchChange = Math.abs(aimHandler.deltaPitch - aimHandler.lastDeltaPitch);

            if (yawChanges.size() >= 3) {

                double yawChangeAvg = 0;
                double pitchChangeAvg = 0;

                // Get avg YAW

                for (double change : yawChanges) {
                    yawChangeAvg+=change;
                }

                yawChangeAvg /= yawChanges.size();

                // Get avg Pitch

                for (double change : pitchChanges) {
                    pitchChangeAvg+=change;
                }

                pitchChangeAvg /= pitchChanges.size();

                //debug("YC: "+yawChangeAvg+" PC: "+pitchChangeAvg);

                if (yawChangeAvg > 35 || pitchChangeAvg > 35) {
                    flag("YCA: "+yawChangeAvg+" PCA: "+pitchChangeAvg+" MAX: 35");
                    event.setCancelled(true);
                    yawChanges.clear();
                    pitchChanges.clear();
                }

                if (yawChanges.size() >= 10) {
                    //debug("RESET");
                    yawChanges.clear();
                    pitchChanges.clear();
                }

            }

            yawChanges.add(yawChange);
            pitchChanges.add(pitchChange);

        }

    }

}