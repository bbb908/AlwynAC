package me.bbb908.alwyn.Checks.impl.Inventory;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.Math.Collection;

public class InventoryDelay2 extends Check {
    public InventoryDelay2() {
        super("Inventory","Delay2", CheckType.Inventory,10, CheckStatus.Experimental);
    }

    long lts = 0L;
    Collection diffs = new Collection(6,true);

    @Override
    public void processPacket(PacketReceiveEvent event) {
        long currentNano = event.getTimestamp();
        double diff = Math.abs(lts - currentNano);

        if (lts != 0) {
            diffs.addItem(diff);
        }

        if (diffs.getListSize() >= 5) {

            double range = diffs.getRange();

            if (range <= 10) {
                flag("Low delay deviation.");
                event.setCancelled(true);
            } else {
                diffs.clear();
            }

        }

        lts = currentNano;

    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lts = 0L;
        diffs.clear();
    }
}