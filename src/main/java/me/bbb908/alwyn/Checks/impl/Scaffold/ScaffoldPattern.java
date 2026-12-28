package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import me.bbb908.alwyn.Util.ScaffoldingUtil;
import org.bukkit.inventory.ItemStack;

public class ScaffoldPattern extends Check {

    private int movements, jumps, noJump, sameYStreak;
    private double lastY;
    private boolean sameY;
    private boolean placed;

    public ScaffoldPattern() {
        super("Scaffold", "Pattern", CheckType.Scaffold, 5, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        Profile profile = getProfile();
        if (profile == null) return;

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);

            Vector3i pos = ScaffoldingUtil.getPlacedBlockPosition(packet);
            int face = packet.getFace() != null ? packet.getFace().getFaceValue() : 255;

            if (pos.x != -1 && (pos.y != 255 && pos.y != -1) && pos.z != -1) {

                if (face != 1) {

                    if (movements <= 10) {
                        ItemStack item = ScaffoldingUtil.getItemInHand(packet, profile);
                        if (item != null && item.getType().isBlock()) {

                            MovementPacker.MoveData location = profile.getMovementPacker().currentPosition;
                            if (location == null) {
                                movements = 0;
                                return;
                            }

                            double dx = location.x - pos.x;
                            double dy = location.y - pos.y;
                            double dz = location.z - pos.z;
                            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);

                            if (distance <= 2.0
                                    && ScaffoldingUtil.isNotGroundBridging(profile)
                                    && location.y > pos.y) {

                                sameY = (lastY == pos.y);

                                lastY = pos.y;

                                placed = true;
                            }
                        }
                    }
                }
            }
            movements = 0;
        } else if (PacketCategoryUtil.isFlyingPacket(event.getPacketType())) {
            ++movements;

            MovementPacker movement = profile.getMovementPacker();

            if (placed) {
                float baseSpeed = profile.getPlayer() != null
                        ? profile.getPlayer().getWalkSpeed() * 1.8f
                        : 0.1f * 1.8f;
                boolean eligible = movement.deltaXZ > baseSpeed
                        && movement.elapsed(movement.lastVelocityTaken) > 5;
                if (eligible) {
                    if (!sameY) sameYStreak = 0;
                    if ((movement.jumped || movement.jumpedLastTick)
                            || (!movement.onGroundPacket && sameY)) {
                        if (sameY) {
                            ++sameYStreak;
                        }
                        ++jumps;
                    } else {
                        ++noJump;
                    }
                }
            }

            if (jumps > 10 && noJump >= 0) {
                if (jumps > noJump && sameYStreak > 2) {
                    String info = String.format("J %s, NJ %s SY %s", jumps, noJump, sameYStreak);

                    flag("* Scaffold pattern" +
                            "\n" + info);
                }
                sameYStreak = jumps = noJump = 0;
            }
            placed = false;
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        movements = 0;
        jumps = 0;
        noJump = 0;
        sameYStreak = 0;
        lastY = 0;
        sameY = false;
        placed = false;
    }
}
