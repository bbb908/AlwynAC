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

    // Kinematic tracking state
    private float lastYaw = Float.NaN;
    private float lastPitch = Float.NaN;
    private float lastVYaw = 0.0F;
    private float lastVPitch = 0.0F;

    // Combat tracking window (in milliseconds)
    private long lastHitMs = 0L;
    private static final long COMBAT_WINDOW_MS = 1500L;
    private static final int MIN_SAMPLE_SIZE = 20;

    // Metric collection pairs: (ln(Curvature), ln(Speed))
    private final List<KinematicPair> samples = new ArrayList<>();

    private RotationPacker aimHandler = null;
    private MovementPacker movementHandler = null;

    @Override
    public void processPacket(PacketReceiveEvent event) {
        if (aimHandler == null) aimHandler = getProfile().getRotationPacker();
        if (movementHandler == null) movementHandler = getProfile().getMovementPacker();

        // 1. Combat Trigger Registration
        if (event.getPacketType() == PacketType.Play.Client.INTERACT_ENTITY) {
            WrapperPlayClientInteractEntity packet = new WrapperPlayClientInteractEntity(event);
            if (packet.getAction() == WrapperPlayClientInteractEntity.InteractAction.ATTACK) {
                lastHitMs = System.currentTimeMillis();
            }
            return;
        }

        // 2. Parse Rotation Packets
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

        // First frame initialization
        if (Float.isNaN(lastYaw) || Float.isNaN(lastPitch)) {
            lastYaw = currentYaw;
            lastPitch = currentPitch;
            return;
        }

        // 3. Compute First Derivatives (Signed Angular Velocities)
        float dYaw = wrapDegrees(currentYaw - lastYaw);
        float dPitch = currentPitch - lastPitch;

        // 4. Compute Second Derivatives (Signed Angular Accelerations)
        float accelYaw = dYaw - lastVYaw;
        float accelPitch = dPitch - lastVPitch;

        // Filter extreme pitch limits (prevent Gimbal Lock / Polar Coordinate singularities)
        boolean pitchClamped = Math.abs(currentPitch) >= 89.0F || Math.abs(lastPitch) >= 89.0F;

        // Only sample kinematics during high-engagement combat states
        boolean inCombat = (System.currentTimeMillis() - lastHitMs) <= COMBAT_WINDOW_MS;

        if (inCombat && !pitchClamped) {
            double speedSq = (dYaw * dYaw) + (dPitch * dPitch);
            double speed = Math.sqrt(speedSq);

            // Numerator of curvature: |Yaw' * Pitch'' - Pitch' * Yaw''|
            double num = Math.abs((dYaw * accelPitch) - (dPitch * accelYaw));
            // Denominator of curvature: (Speed^2)^(3/2) = Speed^3
            double denom = speedSq * speed;

            // Biological filtering: Exclude mouse-lift/micro-jitter (too slow) and instant snaps (teleport/flick)
            if (denom > 1e-5 && speed >= 0.8D && speed <= 32.0D) {
                double curvature = num / denom;

                // Restrict curvature to valid curved-motion domain (ignore collinear trajectories and erratic pivots)
                if (curvature >= 0.02D && curvature <= 35.0D) {
                    samples.add(new KinematicPair(Math.log(curvature), Math.log(speed)));
                }
            }
        }

        // Evaluate statistical sample space once threshold is met or window expires
        if (samples.size() >= MIN_SAMPLE_SIZE) {
            evaluatePowerLawRegression();
            samples.clear();
        } else if (!inCombat && !samples.isEmpty()) {
            // Player left combat before window filled; discard incomplete sequences
            samples.clear();
        }

        // Update historical state
        lastVYaw = dYaw;
        lastVPitch = dPitch;
        lastYaw = currentYaw;
        lastPitch = currentPitch;
    }

    /**
     * Executes Ordinary Least Squares (OLS) regression over the collected sample space:
     * ln(V) = ln(alpha) - beta * ln(kappa)
     */
    private void evaluatePowerLawRegression() {
        int n = samples.size();
        double sumX = 0.0D; // ln(kappa)
        double sumY = 0.0D; // ln(V)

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

        // Guard against zero-curvature variance (e.g., straight-line motion lacking bends)
        if (sxx < 0.35D || syy < 1e-4D) {
            decreaseBuffer(0.15D);
            return;
        }

        // Slope m = Cov(X, Y) / Var(X). From ln(V) = ln(a) - beta * ln(K), m = -beta => beta = -m
        double slope = sxy / sxx;
        double beta = -slope;

        // Coefficient of determination: R^2 = (Cov(X, Y)^2) / (Var(X) * Var(Y))
        double rSquared = (sxy * sxy) / (sxx * syy);

        /*
         * VIOLATION CLASSIFICATION:
         *
         * 1. Spline / Linear Path Generator (beta <= 0.05):
         *    The speed does not decelerate as curvature tightens (violates neuromuscular mechanics).
         *
         * 2. Inverted Curve Dynamics (slope >= 0.08 => beta <= -0.08):
         *    The crosshair moves FASTER as curvature tightens. Common artifact of Bézier smoothers
         *    using uniform parametric time deltas.
         *
         * 3. Uncorrelated Motion Profiles (rSquared < 0.10):
         *    Trajectory has high curvature dynamics but velocity changes occur independently of the path geometry.
         *
         * 4. Over-Engineered Polynomial Clamping (beta > 0.65 with high R^2):
         *    Hyper-deceleration that exceeds physiological limits of physical arm mass.
         */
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
            // Compliant with Two-Thirds Power Law
            decreaseBuffer(0.35D);
        }
    }

    /**
     * Normalizes an angular delta into the [-180, 180] degree domain.
     */
    private float wrapDegrees(float angle) {
        angle %= 360.0F;
        if (angle >= 180.0F) angle -= 360.0F;
        if (angle < -180.0F) angle += 360.0F;
        return angle;
    }

    /**
    * Immutable container for regression coordinates.
    **/
    private record KinematicPair(double lnCurvature, double lnSpeed) { }
}