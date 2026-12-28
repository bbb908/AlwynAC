package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import me.bbb908.alwyn.Util.Math.Collection;

public class HeuristicD extends Check {
    public HeuristicD() {
        super(
                "Aim",
                "D",
                CheckType.Heuristic,
                3,
                CheckStatus.Experimental
                );
    }

    Collection diffs = new Collection(20,false);

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (!PacketCategoryUtil.isAttackPacket(event)) return;

        RotationPacker aimHandler = getProfile().getRotationPacker();

        WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);

        if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {

            double yawChange = Math.abs(aimHandler.deltaYaw - aimHandler.lastDeltaYaw);
            double pitchChange = Math.abs(aimHandler.deltaPitch - aimHandler.lastDeltaPitch);

            double rotDifference = Math.abs(yawChange-pitchChange);

            if (yawChange >= 1.5 && pitchChange >= 1.5) {
                diffs.addItem(rotDifference);

                if (diffs.getListSize() >= 10) {
                    double weightedDiff = diffs.getAverage();

                    if (weightedDiff < 0.2) {
                        flag("Linear aim. Avg Y-P Diff: "+rotDifference);
                        event.setCancelled(true);
                    }

                    diffs.clear();
                }
            }

        }

    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        diffs.clear();
    }

}