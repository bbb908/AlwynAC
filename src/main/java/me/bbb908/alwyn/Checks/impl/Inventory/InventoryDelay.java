package me.bbb908.alwyn.Checks.impl.Inventory;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientClickWindow;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.Math.Collection;

public class InventoryDelay extends Check {
    public InventoryDelay() {
        super("Inventory","Delay", CheckType.Inventory,10, CheckStatus.Experimental);
    }

    long lts = 0L;
    Collection diffs = new Collection(6,true);

    @Override
    public void processPacket(PacketReceiveEvent event) {
        WrapperPlayClientClickWindow packet = new WrapperPlayClientClickWindow(event);

        long currentNano = event.getTimestamp();
        double diff = Math.abs(lts - currentNano);

        if (packet.getWindowClickType() == WrapperPlayClientClickWindow.WindowClickType.THROW) {
            diff*=3;
        }

        if (lts != 0) {
            diffs.addItem(diff);
        }

        if (diffs.getListSize() >= 5) {

            double avgDiff = diffs.getAverage();

            if (avgDiff < 100) {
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