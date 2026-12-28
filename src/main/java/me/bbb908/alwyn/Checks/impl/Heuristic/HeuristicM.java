package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientInteractEntity;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerPositionAndRotation;
import com.github.retrooper.packetevents.wrapper.play.client.WrapperPlayClientPlayerRotation;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.MovementPacker;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;

import java.util.ArrayList;
import java.util.List;

public class HeuristicM extends Check {

    public HeuristicM() {
        super("Aim", "M", CheckType.Heuristic, 10, CheckStatus.Experimental);
    }

    private float lastYaw = Float.NaN;
    private float lastPitch = Float.NaN;
    private float lastVYaw = 0.0F;
    private float lastVPitch = 0.0F;

    private long lastHitMs = 0L;
    private static final long COMBAT_WINDOW_MS = 1500L;
    private static final int MIN_SAMPLE_SIZE = 20;

    private final List<KinematicPair> samples = new ArrayList<>();

    private RotationPacker aimHandler = null;
    private MovementPacker movementHandler = null;

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (aimHandler == null) aimHandler = getProfile().getRotationPacker();
        if (movementHandler == null) movementHandler = getProfile().getMovementPacker();

        if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
            if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
                lastHitMs = System.currentTimeMillis();
            }
            return;
        }

        boolean isRot = event.getPacketType() == PacketType.Play.Client.PLAYER_ROTATION;
        boolean isPosRot = event.getPacketType() == PacketType.Play.Client.PLAYER_POSITION_AND_ROTATION;

        if (!isRot && !isPosRot) return;

        float currentYaw;
        float currentPitch;

        if (isRot) {
            WrapperPlayClientPlayerRotation p = new WrapperPlayClientPlayerRotation(event);
            currentYaw = p.getYaw();
            currentPitch = p.getPitch();
        } else {
            WrapperPlayClientPlayerPositionAndRotation p = new WrapperPlayClientPlayerPositionAndRotation(event);
            currentYaw = p.getYaw();
            currentPitch = p.getPitch();
        }

        if (Float.isNaN(lastYaw) || Float.isNaN(lastPitch)) {
            lastYaw = currentYaw;
            lastPitch = currentPitch;
            return;
        }

        float dYaw = wrapDegrees(currentYaw - lastYaw);
        float dPitch = currentPitch - lastPitch;

        float accelYaw = dYaw - lastVYaw;
        float accelPitch = dPitch - lastVPitch;

        boolean pitchClamped = Math.abs(currentPitch) >= 89.0F || Math.abs(lastPitch) >= 89.0F;

        boolean inCombat = (System.currentTimeMillis() - lastHitMs) <= COMBAT_WINDOW_MS;

        if (inCombat && !pitchClamped) {
            double speedSq = (dYaw * dYaw) + (dPitch * dPitch);
            double speed = Math.sqrt(speedSq);

            double num = Math.abs((dYaw * accelPitch) - (dPitch * accelYaw));
            double denom = speedSq * speed;

            if (denom > 1e-5 && speed >= 0.8D && speed <= 32.0D) {
                double curvature = num / denom;

                if (curvature >= 0.02D && curvature <= 35.0D) {
                    samples.add(new KinematicPair(Math.log(curvature), Math.log(speed)));
                }
            }
        }

        if (samples.size() >= MIN_SAMPLE_SIZE) {
            evaluatePowerLawRegression();
            samples.clear();
        } else if (!inCombat && !samples.isEmpty()) {
            samples.clear();
        }

        lastVYaw = dYaw;
        lastVPitch = dPitch;
        lastYaw = currentYaw;
        lastPitch = currentPitch;
    }

    private void evaluatePowerLawRegression() {
        int n = samples.size();
        double sumX = 0.0D;
        double sumY = 0.0D;

        for (KinematicPair pair : samples) {
            sumX += pair.lnCurvature;
            sumY += pair.lnSpeed;
        }

        double meanX = sumX / n;
        double meanY = sumY / n;

        double sxx = 0.0D;
        double syy = 0.0D;
        double sxy = 0.0D;

        for (KinematicPair pair : samples) {
            double dx = pair.lnCurvature - meanX;
            double dy = pair.lnSpeed - meanY;
            sxx += dx * dx;
            syy += dy * dy;
            sxy += dx * dy;
        }

        if (sxx < 0.35D || syy < 1e-4D) {
            decreaseBuffer(0.15D);
            return;
        }

        double slope = sxy / sxx;
        double beta = -slope;

        double rSquared = (sxy * sxy) / (sxx * syy);

        boolean invalidBeta = beta < 0.08D || beta > 0.65D;
        boolean invertedDynamics = slope > 0.05D;
        boolean decoupledSpline = rSquared < 0.12D;

        if ((invalidBeta || invertedDynamics || decoupledSpline) && rSquared >= 0.05D) {
            double addedBuffer = (invalidBeta ? 1.0D : 0.5D) + (invertedDynamics ? 0.75D : 0.0D);
            increaseBuffer(addedBuffer);

            if (getBuffer() > 3.5D) {
                flag(String.format("beta=%.3f, r2=%.3f, slope=%.3f, n=%d, buf=%.1f",
                        beta, rSquared, slope, n, getBuffer()));
            }
        } else {
            decreaseBuffer(0.35D);
        }
    }

    private float wrapDegrees(float angle) {
        angle %= 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }

    private record KinematicPair(double lnCurvature, double lnSpeed) { }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        lastYaw = Float.NaN;
        lastPitch = Float.NaN;
        lastVYaw = 0.0f;
        lastVPitch = 0.0f;
        lastHitMs = 0L;
        samples.clear();
        aimHandler = null;
        movementHandler = null;
    }
}