package me.bbb908.alwyn.Checks.impl.Scaffold;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.User;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import me.bbb908.alwyn.Util.Math.MathUtil;
import me.bbb908.alwyn.Util.ScaffoldingUtil;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;

import java.util.LinkedList;
import java.util.Queue;

public class ScaffoldRightClick extends Check {

    private final Queue<Integer> delays = new LinkedList<>();
    private int movements;

    public ScaffoldRightClick() {
        super("Scaffold", "RightClick", CheckType.Scaffold, 5, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (isNewerThan16(event)) return;

        Profile profile = getProfile();
        if (profile == null) return;

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            WrapperPlayClientPlayerBlockPlacement packet = new WrapperPlayClientPlayerBlockPlacement(event);

            Vector3i blockPos = ScaffoldingUtil.get420Johannes(packet);
            Block block = ScaffoldingUtil.getChunkBlockAt(profile, blockPos);

            if (block != null) {
                ItemStack item = ScaffoldingUtil.getItemInHand(packet, profile);
                boolean additionable = item != null
                        && block.getType() == item.getType()
                        && ScaffoldingUtil.isNotGroundBridging(profile);

                if (movements != 4 && movements < 10 && additionable) {
                    if (item != null && item.getType().isBlock()) {
                        if (delays.add(movements) && delays.size() == 50) {
                            double avg = MathUtil.getAverage(delays);
                            double stDev = MathUtil.getStandardDeviation(delays);

                            double cps = 20.0 / avg;

                            if (avg < 1.25 && stDev < 0.075) {
                                String info = String.format("CPS %.3f AVG %s STD %s", cps, avg, stDev);

                                flag("* Rightclicker" +
                                        "\n" + info);
                            }

                            delays.clear();
                        }
                    }
                }
            }

            movements = 0;
        } else if (PacketCategoryUtil.isFlyingPacket(event.getPacketType())) {
            ++movements;
        }
    }

    private boolean isNewerThan16(PacketReceiveEvent event) {
        User user = event.getUser();
        if (user == null || user.getClientVersion() == null) {
            return false;
        }

        return user.getClientVersion().getProtocolVersion() > 754;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        delays.clear();
        movements = 0;
    }
}
