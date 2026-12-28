package me.bbb908.alwyn.PlayerData;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.player.DiggingAction;
import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.util.Vector3d;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerDigging;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerFlying;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPosition;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityTeleport;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityVelocity;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerRespawn;
import me.bbb908.alwyn.Alwyn;
import me.bbb908.alwyn.Engines.VelocityEngine;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import java.util.HashMap;

public class Profile {

    private final Player player;
    private boolean active = true;

    public Vector3d appliedVelocity = new Vector3d(0,0,0);
    public long velocityPacketSentTime = 0;
    public int velocityRemainingTicks = 0;
    public double velocityCompensationAmount = 0;

    private static final long RECENT_PLACE_MS = 150L;
    private static final long DIG_STOP_GRACE_MS = 400L;
    private static final long DIG_START_GRACE_MS = 150L;
    private boolean diggingBlock;
    private long lastDigStart;
    private long lastDigEnd;
    private long lastBlockPlace;
    private boolean placing;
    private boolean usingItem;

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
            movementPacker.processFlying(packet.isOnGround());
        }

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_FLYING) {
            WrapperPlayClientPlayerFlying packet = new WrapperPlayClientPlayerFlying(event);

            movementPacker.processFlying(packet.isOnGround());
        }

        if (PacketCategoryUtil.isMovementPacket(event.getPacketType()) && velocityRemainingTicks > 0) {
            velocityRemainingTicks--;
        }

        boolean movementOrTick = PacketCategoryUtil.isMovementPacket(event.getPacketType())
                || event.getPacketType() == PacketType.Play.Client.PLAYER_FLYING
                || event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION
                || event.getPacketType() == PacketType.Play.Client.CLIENT_TICK_END;
        if (movementOrTick) {
            placing = false;
        }

        if (event.getPacketType() == PacketType.Play.Client.PLAYER_DIGGING) {
            WrapperPlayClientPlayerDigging digging = new WrapperPlayClientPlayerDigging(event);
            DiggingAction action = digging.getAction();
            if (action != null) {
                long now = System.currentTimeMillis();
                if (action == DiggingAction.START_DIGGING) {
                    lastDigStart = now;
                    // Creative instantly breaks the block without a STOP/ABORT packet.
                    if (player != null && player.getGameMode() == GameMode.CREATIVE) {
                        diggingBlock = false;
                        lastDigEnd = now;
                    } else {
                        diggingBlock = true;
                    }
                } else if (action == DiggingAction.FINISHED_DIGGING
                        || action == DiggingAction.CANCELLED_DIGGING) {
                    diggingBlock = false;
                    lastDigEnd = now;
                } else if (action == DiggingAction.RELEASE_USE_ITEM
                        || action == DiggingAction.DROP_ITEM
                        || action == DiggingAction.DROP_ITEM_STACK
                        || action == DiggingAction.SWAP_ITEM_WITH_OFFHAND) {
                    usingItem = false;
                }
            }
        } else if (event.getPacketType() == PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) {
            lastBlockPlace = System.currentTimeMillis();
            placing = true;
        } else if (event.getPacketType() == PacketType.Play.Client.USE_ITEM) {
            usingItem = true;
        } else if (event.getPacketType() == PacketType.Play.Client.HELD_ITEM_CHANGE) {
            usingItem = false;
            placing = false;
        } else if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity interact = new WrapperPlayClientInteractEntity(event);
            if (interact.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
                usingItem = false;
                diggingBlock = false;
            }
        }
    }

    public boolean isDiggingBlock() {
        return diggingBlock;
    }

    public long getLastDigStart() {
        return lastDigStart;
    }

    public long getLastDigEnd() {
        return lastDigEnd;
    }

    public long getLastBlockPlace() {
        return lastBlockPlace;
    }

    public boolean wasDiggingRecently(long now, long windowMs) {
        return diggingBlock || now - lastDigEnd < windowMs;
    }

    public boolean isRecentlyPlacing(long now) {
        return placing || now - lastBlockPlace < RECENT_PLACE_MS;
    }

    public boolean isPlacing() {
        return placing;
    }

    public boolean isUsingItem() {
        return usingItem;
    }

    /**
     * Mirrors the digging/recent-dig window used by the combat click checks:
     * currently digging, within 8 ticks of finishing a dig, or within 3 ticks
     * of starting one.
     */
    public boolean isHasDig() {
        long now = System.currentTimeMillis();
        return diggingBlock
                || now - lastDigEnd <= DIG_STOP_GRACE_MS
                || now - lastDigStart <= DIG_START_GRACE_MS;
    }

    public void processServerPacket(PacketSendEvent event) {

        if (!active) return;

        if (event.getPacketType() == PacketType.Play.Server.ENTITY_VELOCITY) {

            WrapperPlayServerEntityVelocity packet = new WrapperPlayServerEntityVelocity(event);

            if (packet.getEntityId() == player.getEntityId()) {

                appliedVelocity = packet.getVelocity();
                velocityPacketSentTime = System.currentTimeMillis();
                movementPacker.onVelocityTaken();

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

    public void resetForRespawn(double x, double y, double z, float yaw, float pitch) {
        movementPacker.resetForRespawn(new MovementPacker.MoveData(x, y, z, true, yaw, pitch));
        rotationPacker.resetForRespawn(new RotationPacker.RotationData(yaw, pitch));

        appliedVelocity = new Vector3d(0, 0, 0);
        velocityPacketSentTime = 0;
        velocityRemainingTicks = 0;
        velocityCompensationAmount = 0;
        diggingBlock = false;
        lastDigStart = 0L;
        lastDigEnd = 0L;
        lastBlockPlace = 0L;
        placing = false;
        usingItem = false;

        if (Alwyn.instance != null && Alwyn.instance.checkManager != null) {
            Alwyn.instance.checkManager.resetChecksForProfile(this);
        }
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public MovementPacker getMovementPacker() {
        return movementPacker;
    }
    public RotationPacker getRotationPacker() {return rotationPacker;}

}
