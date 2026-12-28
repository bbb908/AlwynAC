package me.bbb908.alwyn.PlayerData.DataPackers;

import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import me.bbb908.alwyn.Util.Math.SensitivityInterpreter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

public class RotationPacker {

    public RotationData currentRotation;
    public RotationData lastRotation;

    public float currentYaw = -9e9f;
    public float currentPitch = -9e9f;
    public float lastYaw = -9e9f;
    public float lastPitch = -9e9f;

    public float deltaYaw = -9e9f;
    public float deltaPitch = -9e9f;
    public float lastDeltaYaw = -9e9f;
    public float lastDeltaPitch = -9e9f;

    public float yawAccel = -9e9f;
    public float pitchAccel = -9e9f;

    public float accelYaw = 0.0f;
    public float accelPitch = 0.0f;

    public float signedDeltaYaw = 0.0f;
    public float signedDeltaPitch = 0.0f;
    
    public float totalAccel = -9e9f;
    public List<Double> pitchDeltas = new ArrayList<>();

    public int sens = 0;

    public void processRotation(RotationData RotationData) {

        currentRotation = RotationData;

        currentYaw = currentRotation.yaw;
        currentPitch = currentRotation.pitch;

        if (lastRotation != null) {

            lastYaw = lastRotation.yaw;
            lastPitch = lastRotation.pitch;

            lastDeltaYaw = deltaYaw;
            lastDeltaPitch = deltaPitch;

            deltaYaw = Math.abs(currentYaw - lastYaw);
            deltaPitch = Math.abs(currentPitch - lastPitch);

            pitchDeltas.add((double) deltaPitch);

            if (pitchDeltas.size() >= 20) {
                sens = SensitivityInterpreter.estimateSensitivity(pitchDeltas);

                pitchDeltas.clear();
            }

            signedDeltaYaw = wrapAngleTo180(currentYaw - lastYaw);
            signedDeltaPitch = currentPitch - lastPitch;

            totalAccel = (float) Math.hypot(accelYaw, accelPitch);

            yawAccel = currentYaw - lastYaw;
            pitchAccel = currentPitch - lastPitch;

            totalAccel = Math.abs(yawAccel - pitchAccel);
        }

        lastRotation = RotationData;

    }

    public void processRotationPacket(WrapperPlayClientPlayerPositionAndRotation packet) {

        processRotation(new RotationData(
                packet.getYaw(),
                packet.getPitch()
        ));

    }

    public void processRotationPacket(WrapperPlayClientPlayerRotation packet) {

        processRotation(new RotationData(
                packet.getYaw(),
                packet.getPitch()
        ));

    }

    public void resetForRespawn(RotationData rotation) {

        currentRotation = rotation;
        lastRotation = rotation;

        currentYaw = rotation.yaw;
        currentPitch = rotation.pitch;
        lastYaw = rotation.yaw;
        lastPitch = rotation.pitch;

        deltaYaw = -9e9f;
        deltaPitch = -9e9f;
        lastDeltaYaw = -9e9f;
        lastDeltaPitch = -9e9f;

        yawAccel = -9e9f;
        pitchAccel = -9e9f;
        accelYaw = 0.0f;
        accelPitch = 0.0f;

        signedDeltaYaw = 0.0f;
        signedDeltaPitch = 0.0f;

        totalAccel = -9e9f;
        pitchDeltas.clear();
        sens = 0;

    }

    public static class RotationData {

        public float yaw;
        public float pitch;

        public RotationData(float yaw, float pitch) {
            this.yaw = yaw;
            this.pitch = pitch;
        }
        
    }

    public static float wrapAngleTo180(float angle) {
        angle %= 360.0f;
        if (angle >= 180.0f) angle -= 360.0f;
        if (angle < -180.0f) angle += 360.0f;
        return angle;
    }

}
