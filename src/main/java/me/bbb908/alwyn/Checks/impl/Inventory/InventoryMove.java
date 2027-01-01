package me.bbb908.alwyn.Checks.impl.Inventory;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;

public class InventoryMove extends Check {
    public InventoryMove() {
        super("Inventory","Move", CheckType.MInventory,10, CheckStatus.Experimental);
    }

    long windowClickAt = System.currentTimeMillis() -1000;
    boolean setClick = false;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        MovementPacker movementHandler = getProfile().getMovementPacker();

        if (event.getPacketType() == PacketType.Play.Client.CLICK_WINDOW && (System.currentTimeMillis() - getProfile().velocityPacketSentTime) >= 1000) {

            if (!setClick) {
                setClick = true;
                windowClickAt = System.currentTimeMillis();
            }


            if (movementHandler.deltaXZ > 0.1 && (System.currentTimeMillis() - windowClickAt) > 500) {
                if (increaseBuffer(1) > 3) {
                    flag("(1) Speed: "+movementHandler.deltaXZ);
                    setback();
                    event.setCancelled(true);
                    return;
                }
            }

            if (movementHandler.deltaXZ > 0.18 && (System.currentTimeMillis() - windowClickAt) > 250) {
                flag("(2) Speed: "+movementHandler.deltaXZ);
                setback();
                event.setCancelled(true);
                return;
            }

        }

        if (event.getPacketType() == PacketType.Play.Client.CLOSE_WINDOW) {
            setClick = false;
            decreaseBuffer(100);
        }

    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        windowClickAt = System.currentTimeMillis() - 1000;
        setClick = false;
    }

}