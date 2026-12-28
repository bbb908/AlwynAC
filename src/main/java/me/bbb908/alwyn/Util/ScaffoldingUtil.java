package me.bbb908.alwyn.Util;

import com.github.retrooper.packetevents.protocol.player.InteractionHand;
import com.github.retrooper.packetevents.protocol.world.BlockFace;
import com.github.retrooper.packetevents.util.Vector3i;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerBlockPlacement;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.Profile;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.inventory.ItemStack;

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

    public static ItemStack getItemInHand(WrapperPlayClientPlayerBlockPlacement packet, Profile profile) {
        if (profile == null || profile.getPlayer() == null) {
            return null;
        }

        if (packet.getHand() == InteractionHand.OFF_HAND) {
            return profile.getPlayer().getInventory().getItemInOffHand();
        }

        return profile.getPlayer().getInventory().getItemInMainHand();
    }

    public static boolean isUsableItem(WrapperPlayClientPlayerBlockPlacement packet, Profile profile) {
        ItemStack itemStack = getItemInHand(packet, profile);
        Vector3i origin = packet.getBlockPosition();

        if (itemStack == null || origin == null) {
            return false;
        }

        return origin.x == -1
                && (origin.y == -1 || origin.y == 255 || origin.y == 4095)
                && origin.z == -1
                && (packet.getFace() == BlockFace.OTHER || packet.getFaceId() == 255);
    }

    public static Vector3i getPlacedBlockPosition(WrapperPlayClientPlayerBlockPlacement packet) {
        return applyFaceOffset(packet, 1);
    }

    /**
     * Mirrors the coordinate helper Karhu uses in ScaffoldQ. It offsets the
     * packet's block position in the opposite direction of the clicked face.
     */
    public static Vector3i get420Johannes(WrapperPlayClientPlayerBlockPlacement packet) {
        return applyFaceOffset(packet, -1);
    }

    private static Vector3i applyFaceOffset(WrapperPlayClientPlayerBlockPlacement packet, int direction) {
        Vector3i origin = packet.getBlockPosition();
        if (origin == null) {
            return new Vector3i(0, 0, 0);
        }

        int face = packet.getFace() != null ? packet.getFace().getFaceValue() : 255;
        int x = origin.x;
        int y = origin.y;
        int z = origin.z;

        switch (face) {
            case 0:
                y -= direction;
                break;
            case 1:
                y += direction;
                break;
            case 2:
                z -= direction;
                break;
            case 3:
                z += direction;
                break;
            case 4:
                x -= direction;
                break;
            case 5:
                x += direction;
                break;
            default:
                break;
        }

        return new Vector3i(x, y, z);
    }

    public static boolean isNotGroundBridging(Profile profile) {
        if (profile == null || profile.getPlayer() == null) {
            return false;
        }

        MovementPacker movement = profile.getMovementPacker();
        MovementPacker.MoveData position = movement.currentPosition;
        if (position == null) {
            return false;
        }

        World world = profile.getPlayer().getWorld();
        int blockX = (int) Math.floor(position.x);
        int blockY = (int) Math.floor(position.y - 2.0);
        int blockZ = (int) Math.floor(position.z);

        if (blockY < world.getMinHeight() || blockY >= world.getMaxHeight()) {
            return false;
        }
        if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)) {
            return false;
        }

        Material type = world.getBlockAt(blockX, blockY, blockZ).getType();
        return type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR;
    }

    public static Block getChunkBlockAt(Profile profile, Vector3i position) {
        if (profile == null || profile.getPlayer() == null || position == null) {
            return null;
        }

        World world = profile.getPlayer().getWorld();
        if (position.y < world.getMinHeight() || position.y >= world.getMaxHeight()) {
            return null;
        }
        if (!world.isChunkLoaded(position.x >> 4, position.z >> 4)) {
            return null;
        }

        return world.getBlockAt(position.x, position.y, position.z);
    }

    public static boolean isOnClimbable(Profile profile) {
        if (profile == null || profile.getPlayer() == null) {
            return false;
        }

        MovementPacker.MoveData position = profile.getMovementPacker().currentPosition;
        if (position == null) {
            return false;
        }

        return hasClimbableInBox(profile.getPlayer().getWorld(),
                position.x - 0.3, position.y, position.z - 0.3,
                position.x + 0.3, position.y + 1.8, position.z + 0.3);
    }

    public static boolean isNearClimbable(Profile profile) {
        if (profile == null || profile.getPlayer() == null) {
            return false;
        }

        MovementPacker.MoveData position = profile.getMovementPacker().currentPosition;
        if (position == null) {
            return false;
        }

        return hasClimbableInBox(profile.getPlayer().getWorld(),
                position.x - 1.5, position.y - 2.0, position.z - 1.5,
                position.x + 1.5, position.y + 1.8, position.z + 1.5);
    }

    private static boolean hasClimbableInBox(World world, double minX, double minY, double minZ,
                                             double maxX, double maxY, double maxZ) {
        int fromX = (int) Math.floor(minX);
        int fromY = (int) Math.floor(minY);
        int fromZ = (int) Math.floor(minZ);
        int toX = (int) Math.floor(maxX);
        int toY = (int) Math.floor(maxY);
        int toZ = (int) Math.floor(maxZ);

        for (int x = fromX; x <= toX; x++) {
            for (int z = fromZ; z <= toZ; z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                    continue;
                }
                for (int y = Math.max(world.getMinHeight(), fromY);
                     y <= Math.min(world.getMaxHeight() - 1, toY); y++) {
                    Material type = world.getBlockAt(x, y, z).getType();
                    if (type == Material.VINE || type == Material.LADDER || type == Material.SCAFFOLDING) {
                        return true;
                    }
                }
            }
        }

        return false;
    }
}
