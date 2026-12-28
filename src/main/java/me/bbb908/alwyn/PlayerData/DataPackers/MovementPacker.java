package me.bbb908.alwyn.PlayerData.DataPackers;

import com.github.retrooper.packetevents.protocol.world.Location;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPosition;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import me.bbb908.alwyn.PlayerData.Profile;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

public class MovementPacker {

    public MoveData currentPosition;
    public MoveData lastPosition;
    public MoveData lastGroundPosition;

    public double deltaXZ;
    public double motionY;
    public double lastMotionY;
    public long lastTeleport = System.currentTimeMillis()-10000;

    public int totalTicks;
    public int lastVelocityTaken;
    public boolean onGroundPacket;
    public boolean lastOnGroundPacket;
    public boolean jumped;
    public boolean jumpedLastTick;

    public void processMotion(MoveData moveData) {

        ++totalTicks;

        boolean previousJumped = jumped;
        jumpedLastTick = previousJumped;

        lastOnGroundPacket = onGroundPacket;
        onGroundPacket = moveData.isOnGround;

        currentPosition = moveData;

        if (lastPosition != null) {

            lastMotionY = motionY;
            deltaXZ = currentPosition.getDistance(lastPosition,false);
            motionY = currentPosition.y - lastPosition.y;

        }

        double jumpMotion = 0.42;
        double difference = motionY - jumpMotion;
        jumped = (Math.abs(difference) <= 0.03125 && lastOnGroundPacket && !onGroundPacket)
                || (lastOnGroundPacket && !onGroundPacket && motionY > 0);

        lastPosition = moveData;

        if (moveData.isOnGround) {
            lastGroundPosition = moveData;
        }

    }

    public void processFlying(boolean onGround) {

        ++totalTicks;

        jumpedLastTick = jumped;
        jumped = false;
        lastOnGroundPacket = onGroundPacket;
        onGroundPacket = onGround;

    }

    public void onVelocityTaken() {
        lastVelocityTaken = totalTicks;
    }

    public int elapsed(int tick) {
        if (totalTicks - tick == totalTicks) {
            return 1000;
        }
        return totalTicks - tick;
    }

    public void processMovementPacket(WrapperPlayClientPlayerPositionAndRotation packet) {

        processMotion(new MoveData(
                packet.getPosition().getX(),
                packet.getPosition().getY(),
                packet.getPosition().getZ(),
                packet.isOnGround(),
                packet.getYaw(),
                packet.getPitch()
        ));

    }

    public void processTeleport(MoveData data) {

        currentPosition = data;
        lastPosition = data;
        motionY = 0;
        onGroundPacket = data.isOnGround;
        lastOnGroundPacket = data.isOnGround;
        jumped = false;
        jumpedLastTick = false;

        lastTeleport = System.currentTimeMillis();

    }

    public void resetForRespawn(MoveData data) {

        currentPosition = data;
        lastPosition = data;
        lastGroundPosition = data.isOnGround ? data : null;
        deltaXZ = 0;
        motionY = 0;
        lastMotionY = 0;

        totalTicks = 0;
        lastVelocityTaken = 0;
        onGroundPacket = data.isOnGround;
        lastOnGroundPacket = data.isOnGround;
        jumped = false;
        jumpedLastTick = false;

        lastTeleport = System.currentTimeMillis();

    }

    public boolean hasTeleportedRecently() {
        return System.currentTimeMillis() - lastTeleport < 1500;
    }

    public void processMovementPacket(WrapperPlayClientPlayerPosition packet) {

        processMotion(new MoveData(
                packet.getPosition().getX(),
                packet.getPosition().getY(),
                packet.getPosition().getZ(),
                packet.isOnGround()
        ));

    }

    public static class MoveData {

        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;
        public boolean isOnGround;

        public MoveData(double x, double y, double z, boolean isOnGround, float yaw, float pitch) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.isOnGround = isOnGround;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        public MoveData(double x, double y, double z, boolean isOnGround) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.isOnGround = isOnGround;
        }

        public double getDistance(MoveData moveData,boolean includeY) {
            double xDiff = this.x - moveData.x;
            double yDiff = includeY ? this.y - moveData.y : 0;
            double zDiff = this.z - moveData.z;

            return Math.sqrt(Math.pow(xDiff,2) + Math.pow(yDiff,2) + Math.pow(zDiff,2));
        }

    }

}
