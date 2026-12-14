package me.bbb908.alwyn.Util;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import me.bbb908.alwyn.PlayerData.Profile;
import org.bukkit.Location;
import org.bukkit.block.Block;

public class ScaffoldingUtil {
    public static boolean isCheckable(WrapperPlayClientPlayerBlockPlacement packet, Profile profile) {

        if (packet.getBlockPosition().y > profile.getPlayer().getLocation().getY() -0.8) {
            return false;
        }

        Block blockUnder = profile.getPlayer().getWorld().getBlockAt(new Location(profile.getPlayer().getWorld(),packet.getBlockPosition().x,packet.getBlockPosition().y -1,packet.getBlockPosition().z));

        if (packet.getFace() == BlockFace.UP || packet.getFace() == BlockFace.DOWN) return false;

        /* Makes it very easy for the scaffold checks to be broken, better fix awaiting
        BlockFace player_facing = BlockFace.getBlockFaceByValue(profile.getPlayer().getFacing().ordinal());

        if (player_facing.getOppositeFace() != packet.getFace()) {
            return false;
        }*/

        return !blockUnder.isSolid();

    }
}
