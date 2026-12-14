package me.bbb908.alwyn.PlayerData;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPosition;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerRespawn;
import me.bbb908.alwyn.Engines.VelocityEngine;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.entity.Player;

import java.util.HashMap;

public class Profile {

    private final Player player;
    private boolean active = true;

    public Vector3d appliedVelocity = new Vector3d(0,0,0);
    public long velocityPacketSentTime = 0;
    public int velocityRemainingTicks = 0;
    public double velocityCompensationAmount = 0;

    HashMap<Player,Location> teleportDataHashMap = new HashMap<>();

    MovementPacker movementPacker = new MovementPacker();
    RotationPacker rotationPacker = new RotationPacker();

    public Profile(Player player) {
        this.player = player;
    }

    public Player getPlayer() {
        return player;
    }

    public void processClientPacket(PacketReceiveEvent event) {

        if (!active) return;

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION) {
            WrapperPlayClientPlayerPosition packet = new WrapperPlayClientPlayerPosition(event);

            movementPacker.processMovementPacket(packet);
        }

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION) {
            WrapperPlayClientPlayerPositionAndRotation packet = new WrapperPlayClientPlayerPositionAndRotation(event);

            movementPacker.processMovementPacket(packet);
            rotationPacker.processRotationPacket(packet);
        }

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION) {
            WrapperPlayClientPlayerRotation packet = new WrapperPlayClientPlayerRotation(event);

            rotationPacker.processRotationPacket(packet);
        }

        if (PacketCategoryUtil.isMovementPacket(event.getPacketType()) && velocityRemainingTicks > 0) {
            velocityRemainingTicks--;
        }

    }

    public void processServerPacket(PacketSendEvent event) {

        if (!active) return;

        if (event.getPacketType() == PacketType.Play.Server.ENTITY_VELOCITY) {

            WrapperPlayServerEntityVelocity packet = new WrapperPlayServerEntityVelocity(event);

            if (packet.getEntityId() == player.getEntityId()) {

                appliedVelocity = packet.getVelocity();
                velocityPacketSentTime = System.currentTimeMillis();

                VelocityEngine.VelocityCompensation velocityCompensation = VelocityEngine.calculateExtraForVelocity(this);

                if (velocityCompensation != null) {
                    processVelocity(velocityCompensation);
                }

            }

        }

        if (event.getPacketType() == PacketType.Play.Server.ENTITY_TELEPORT) {
            WrapperPlayServerEntityTeleport packet = new WrapperPlayServerEntityTeleport(event);

            if (packet.getEntityId() == player.getEntityId()) {
                movementPacker.processTeleport(new MovementPacker.MoveData(
                        packet.getPosition().x,
                        packet.getPosition().y,
                        packet.getPosition().z,
                        true,
                        packet.getYaw(),
                        packet.getPitch()
                ));
            }
        }

    }

    public void processVelocity(VelocityEngine.VelocityCompensation velocityCompensation) {

        this.velocityRemainingTicks += (int) Math.min(Math.max(Math.ceil(velocityCompensation.duration),8),30)+1;
        this.velocityCompensationAmount = velocityCompensation.compAmount+0.1;

    }

    public double getVelocityCompensationAmount() {

        if (velocityRemainingTicks > 0) {
            return velocityCompensationAmount;
        }

        return 0d;

    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public MovementPacker getMovementPacker() {
        return movementPacker;
    }
    public RotationPacker getRotationPacker() {return rotationPacker;}

}
