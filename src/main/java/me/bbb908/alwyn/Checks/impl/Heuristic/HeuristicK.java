package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;

public class HeuristicK extends Check {

    public HeuristicK() {
        super("Aim", "K", CheckType.Heuristic, 10, CheckStatus.Experimental);
    }

    private RotationPacker aimHandler = null;
    private MovementPacker movementHandler = null;

    private long lastHitMillis = 0;

    private float lastSignedYaw = 0.0f;
    private float lastDeltaYaw = 0.0f;
    private int postLandingTicks = 0;
    private boolean trackingLandingPhase = false;

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (aimHandler == null) aimHandler = getProfile().getRotationPacker();
        if (movementHandler == null) movementHandler = getProfile().getMovementPacker();

        if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
            if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
                lastHitMillis = System.currentTimeMillis();
            }
            return;
        }

        boolean isRotation = event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION
                || event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;

        if (!isRotation) return;

        boolean inCombat = (System.currentTimeMillis() - lastHitMillis) <= 1250;
        if (!inCombat) {
            trackingLandingPhase = false;
            return;
        }

        float currentSignedYaw = wrapAngleTo180(aimHandler.currentYaw - aimHandler.lastYaw);
        float currentDeltaYaw = Math.abs(currentSignedYaw);

        if (lastDeltaYaw > 15.0f && currentDeltaYaw < 0.15f) {
            trackingLandingPhase = true;
            postLandingTicks = 0;
        }

        if (trackingLandingPhase) {
            postLandingTicks++;

            if (currentDeltaYaw > 0.4f) {
                trackingLandingPhase = false;
                decreaseBuffer(0.25);
            } 
            else if (postLandingTicks >= 4) {
                trackingLandingPhase = false;
                increaseBuffer(1.75);
                if (getBuffer() > 3.5) {
                    flag("Critically Damped Snap (Zero Damping Oscillation) | snap=" 
                            + String.format("%.2f", lastDeltaYaw) 
                            + " buf=" + String.format("%.1f", getBuffer()));
                }
            }
        } else {
            decreaseBuffer(0.15);
        }

        this.lastSignedYaw = currentSignedYaw;
        this.lastDeltaYaw = currentDeltaYaw;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        aimHandler = null;
        movementHandler = null;
        lastHitMillis = 0;
        lastSignedYaw = 0.0f;
        lastDeltaYaw = 0.0f;
        postLandingTicks = 0;
        trackingLandingPhase = false;
    }

    private float wrapAngleTo180(float angle) {
        angle %= 360.0f;
        if (angle >= 180.0f) {
            angle -= 360.0f;
        }
        if (angle < -180.0f) {
            angle += 360.0f;
        }
        return angle;
    }
}