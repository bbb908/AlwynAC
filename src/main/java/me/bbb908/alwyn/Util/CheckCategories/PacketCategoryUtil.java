package me.bbb908.alwyn.Util.CheckCategories;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

public class PacketCategoryUtil {

    public static boolean isMovementPacket(PacketTypeCommon packetType) {
        return packetType == PacketType.Play.Client.PLAYER_POSITION || packetType == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;
    }

    public static boolean isRotationPacket(PacketTypeCommon packetType) {
        return packetType == PacketType.Play.Client.PLAYER_ROTATION || packetType == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;
    }

    public static boolean isFlyingPacket(PacketTypeCommon packetType) {
        return packetType == PacketType.Play.Client.PLAYER_FLYING
                || packetType == PacketType.Play.Client.PLAYER_POSITION
                || packetType == PacketType.Play.Client.PLAYER_ROTATION
                || packetType == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;
    }

    public static boolean isAttackPacket(PacketReceiveEvent event) {

        if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);

            return packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK;
        }

        return false;

    }

    public static boolean isInventoryClick(PacketReceiveEvent event) {
        return event.getPacketType() == PacketType.Play.Client.CLICK_WINDOW;
    }

    public static boolean isBlockPlacePacket(PacketReceiveEvent event) {

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {

            if (event.getPlayer() instanceof Player) {
                ItemStack itemStack = ((Player) event.getPlayer()).getItemInHand();

                if (itemStack.getType().isEmpty()) {
                    return false;
                }

                return itemStack.getType().isBlock();
            }

            return false;

        }

        return false;
    }

}
