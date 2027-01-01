package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.Math.MathUtil;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Location;
import org.bukkit.block.Block;

public class HeuristicB extends Check {

    public HeuristicB() {
        super("Aim", "B", CheckType.Heuristic,10, CheckStatus.Experimental);
    }

    float lastAccel = -9e9f;

    int rotationPacketTicks = 0;
    int acceleratedTicks = 0;
    boolean shouldCancel = false;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event) || (PacketCategoryUtil.isBlockPlacePacket(event) && isCheckable(new WrapperPlayClientPlayerBlockPlacement(event)))) {

            if (shouldCancel) event.setCancelled(true);

            rotationPacketTicks = 20;

        }

        if (PacketCategoryUtil.isRotationPacket(event.getPacketType())) {

            if (rotationPacketTicks > 0 && getProfile().getRotationPacker().pitchAccel != -9e9f) {
                rotationPacketTicks--;

                float totalAccel = getProfile().getRotationPacker().totalAccel;

                if (lastAccel != -9e9f) {

                    float difference = totalAccel - lastAccel;

                    if (!MathUtil.isNegative(difference)) {
                        acceleratedTicks++;

                        if (acceleratedTicks >= 13) {
                            flag("Long acceleration.");
                            shouldCancel = true;
                            acceleratedTicks = 0;
                        }
                    } else {
                        acceleratedTicks = 0;
                    }

                }

                lastAccel = totalAccel;
            }

        } else {
            shouldCancel = false;
        }

    }

    private boolean isCheckable(WrapperPlayClientPlayerBlockPlacement packet) {

        if (packet.getBlockPosition().y > getProfile().getPlayer().getLocation().getY() -0.8) {
            return false;
        }

        Block blockUnder = getProfile().getPlayer().getWorld().getBlockAt(new Location(getProfile().getPlayer().getWorld(),packet.getBlockPosition().x,packet.getBlockPosition().y -1,packet.getBlockPosition().z));

        return !blockUnder.isSolid();
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lastAccel = -9e9f;
        rotationPacketTicks = 0;
        acceleratedTicks = 0;
        shouldCancel = false;
    }

}
