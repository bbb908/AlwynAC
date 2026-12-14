package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;

import java.util.ArrayList;
import java.util.List;

public class HeuristicI extends Check {

    public HeuristicI() {
        super("Aim", "I", CheckType.Heuristic, 10, CheckStatus.Experimental);
    }

    // Kinematic Snapshot to store multi-order derivatives per sample
    private static class KinematicFrame {
        final float deltaYaw;
        final float deltaPitch;
        final float accelYaw;
        final float accelPitch;
        final float jerkYaw;

        public KinematicFrame(float deltaYaw, float deltaPitch, float accelYaw, float accelPitch, float jerkYaw) {
            this.deltaYaw = deltaYaw;
            this.deltaPitch = deltaPitch;
            this.accelYaw = accelYaw;
            this.accelPitch = accelPitch;
            this.jerkYaw = jerkYaw;
        }
    }

    private final List<KinematicFrame> sampleWindow = new ArrayList<>();

    private long lastHitMillis = 0;
    private RotationPacker aimHandler = null;
    private MovementPacker movementHandler = null;

    // Derivative tracking
    private float lastAccelYaw = 0.0f;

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

        boolean inCombatWindow = (System.currentTimeMillis() - lastHitMillis) <= 1250;

        if (inCombatWindow) {
            float dYaw = aimHandler.deltaYaw;
            float dPitch = aimHandler.deltaPitch;

            if (dYaw > 0.05f || dPitch > 0.05f) {
                float accelYaw = dYaw - aimHandler.lastDeltaYaw;
                float accelPitch = dPitch - aimHandler.lastDeltaPitch;

                float jerkYaw = accelYaw - lastAccelYaw;

                lastAccelYaw = accelYaw;

                sampleWindow.add(new KinematicFrame(dYaw, dPitch, accelYaw, accelPitch, jerkYaw));

                if (sampleWindow.size() >= 25) {
                    analyzeKinematics(sampleWindow);
                    sampleWindow.clear();
                }
            }
        } else {
            if (sampleWindow.size() >= 15) {
                analyzeKinematics(sampleWindow);
            }
            sampleWindow.clear();
        }
    }

    private void analyzeKinematics(List<KinematicFrame> window) {
        int snapStops = 0;
        int linearVelocityStreak = 0;
        int maxLinearStreak = 0;

        for (int i = 1; i < window.size(); i++) {
            KinematicFrame curr = window.get(i);
            KinematicFrame prev = window.get(i - 1);

            /*
             * Vector 1: Snap & Dead Stop (Instant Deceleration)
             * Player snaps with high angular velocity (> 15 deg/tick) and abruptly comes
             * to an immediate halt (< 0.2 deg/tick) with zero deceleration cushion.
             */
            if (prev.deltaYaw > 10.0f && curr.deltaYaw < 0.25f) {
                snapStops++;
            }

            /*
             * Vector 2: Constant Velocity (Zero Jerk / Linear Smoothing)
             * Hand friction and mouse sensor polling rate naturally create slight acceleration
             * variance. Machines often output identical delta increments.
             */
            float accelDiff = Math.abs(curr.accelYaw);
            if (curr.deltaYaw > 1.5f && accelDiff < 0.001f) {
                linearVelocityStreak++;
                maxLinearStreak = Math.max(maxLinearStreak, linearVelocityStreak);
            } else {
                linearVelocityStreak = 0;
            }
        }

        if (snapStops >= 2) {
            increaseBuffer(2.5);
            if (getBuffer() > 4.0) {
                flag("Snap-and-Stop detected | snaps=" + snapStops + " buf=" + String.format("%.1f", getBuffer()));
            }
        }
        else if (maxLinearStreak >= 2) {
            increaseBuffer(1.75);
            if (getBuffer() > 3.5) {
                flag("Linear Interpolation | streak=" + maxLinearStreak + " buf=" + String.format("%.1f", getBuffer()));
            }
        }
        else {
            decreaseBuffer(0.25);
        }
    }
}