package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.Math.Collection;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.Location;
import org.bukkit.block.Block;

public class HeuristicA extends Check {

    public HeuristicA() {
        super("Aim", "A", CheckType.Heuristic,3, CheckStatus.Experimental);
    }

    Collection pitchAccel = new Collection(12,true);
    Collection yawAccel = new Collection(12,true);

    int rotationPacketTicks = 0;
    int persistedHigh = 0;
    int persistedHighMiti = 0;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event) || (PacketCategoryUtil.isBlockPlacePacket(event) && isCheckable(new WrapperPlayClientPlayerBlockPlacement(event)))) {

            rotationPacketTicks = 20;

            if (persistedHighMiti > 0) {
                mitigateAttack(0.25,1000);
            }

        }

        if (PacketCategoryUtil.isRotationPacket(event.getPacketType())) {

            if (rotationPacketTicks > 0 && getProfile().getRotationPacker().pitchAccel != -9e9f) {
                rotationPacketTicks--;

                pitchAccel.addItem(getProfile().getRotationPacker().pitchAccel);
                yawAccel.addItem(getProfile().getRotationPacker().yawAccel);

                if (pitchAccel.getListSize() >= 10) {

                    double avgPitchAccel = pitchAccel.getAverage();
                    double avgYawAccel = yawAccel.getAverage();

                    double difference = Math.abs(avgPitchAccel-avgYawAccel);

                    if (difference < 1) {
                        persistedHigh = 0;
                        persistedHighMiti = 0;
                        decreaseBuffer(0.25);
                    } else {
                        persistedHigh+=1;

                        if (persistedHighMiti > 0) {
                            persistedHighMiti += 1;
                        }

                        if (persistedHigh >= 80) {
                            persistedHighMiti = persistedHigh;
                            persistedHigh = 0;
                        }
                    }

                }
            } else {
                pitchAccel.clear();
                yawAccel.clear();
            }

        }

    }

    private boolean isCheckable(WrapperPlayClientPlayerBlockPlacement packet) {

        if (packet.getBlockPosition().y > getProfile().getPlayer().getLocation().getY() -0.8) {
            return false;
        }

        Block blockUnder = getProfile().getPlayer().getWorld().getBlockAt(new Location(getProfile().getPlayer().getWorld(),packet.getBlockPosition().x,packet.getBlockPosition().y -1,packet.getBlockPosition().z));

        if (packet.getFace() == BlockFace.UP || packet.getFace() == BlockFace.DOWN) return false;

        return !blockUnder.isSolid();
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        pitchAccel.clear();
        yawAccel.clear();
        rotationPacketTicks = 0;
        persistedHigh = 0;
        persistedHighMiti = 0;
    }

}
