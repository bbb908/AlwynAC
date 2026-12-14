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

public class HeuristicJ extends Check {

    public HeuristicJ() {
        super("Aim", "J", CheckType.Heuristic, 10, CheckStatus.Experimental);
    }

    private record AxisFrame(float deltaYaw, float deltaPitch, float pitch) {}

    private final List<AxisFrame> frames = new ArrayList<>();
    
    private long lastHitMillis = 0;
    private RotationPacker aimHandler = null;
    private MovementPacker movementHandler = null;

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

        if (inCombat) {
            float dYaw = aimHandler.deltaYaw;
            float dPitch = aimHandler.deltaPitch;
            float pitch = aimHandler.currentPitch;

            if (dYaw > 0.1f || dPitch > 0.1f) {
                frames.add(new AxisFrame(dYaw, dPitch, pitch));

                if (frames.size() >= 25) {
                    analyzeContamination(frames);
                    frames.clear();
                }
            }
        } else {
            if (frames.size() >= 15) {
                analyzeContamination(frames);
            }
            frames.clear();
        }
    }

    private void analyzeContamination(List<AxisFrame> window) {
        int zeroPitchHighYawTicks = 0;
        int maxConsecutiveZeroPitch = 0;
        int currentConsecutiveZeroPitch = 0;

        int orthogonalSteps = 0;

        for (int i = 0; i < window.size(); i++) {
            AxisFrame current = window.get(i);

            if (Math.abs(current.pitch) >= 89.0f) {
                currentConsecutiveZeroPitch = 0;
                continue;
            }

            /*
             * Vector 1: Biomechanical Arc Absence (Zero Pitch during High Yaw)
             * Moving the mouse horizontally across a desk naturally creates micro-pitch changes.
             * A deltaPitch of 0.0000 during a rapid turn (> 6.5 degrees) is physically unnatural.
             */
            if (current.deltaYaw > 6.5f && current.deltaPitch < 0.0001f) {
                zeroPitchHighYawTicks++;
                currentConsecutiveZeroPitch++;
                maxConsecutiveZeroPitch = Math.max(maxConsecutiveZeroPitch, currentConsecutiveZeroPitch);
            } else {
                currentConsecutiveZeroPitch = 0;
            }

            /*
             * Vector 2: Orthogonal Axis Stepping (Decoupled Calculation)
             * Checks if the client rotates ONLY Yaw on tick t, and ONLY Pitch on tick t+1.
             */
            if (i > 0) {
                AxisFrame prev = window.get(i - 1);

                boolean prevYawOnly = prev.deltaYaw > 3.0f && prev.deltaPitch < 0.0001f;
                boolean currPitchOnly = current.deltaPitch > 3.0f && current.deltaYaw < 0.0001f;

                boolean prevPitchOnly = prev.deltaPitch > 3.0f && prev.deltaYaw < 0.0001f;
                boolean currYawOnly = current.deltaYaw > 3.0f && current.deltaPitch < 0.0001f;

                if ((prevYawOnly && currPitchOnly) || (prevPitchOnly && currYawOnly)) {
                    orthogonalSteps++;
                }
            }
        }

        if (maxConsecutiveZeroPitch >= 2 || zeroPitchHighYawTicks >= 4) {
            increaseBuffer(2.0);
            if (getBuffer() > 4.0) {
                flag("Unnatural Flat Axis | consecutive=" + maxConsecutiveZeroPitch 
                        + " total=" + zeroPitchHighYawTicks 
                        + " buf=" + String.format("%.1f", getBuffer()));
            }
        }
        else if (orthogonalSteps >= 2) {
            increaseBuffer(2.5);
            if (getBuffer() > 3.5) {
                flag("Orthogonal Stepping | steps=" + orthogonalSteps 
                        + " buf=" + String.format("%.1f", getBuffer()));
            }
        }
        else {
            decreaseBuffer(0.35);
        }
    }
}