package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * HeuristicV - Local aim acceleration profile.
 *
 * Interpolating aimbots do not move the crosshair by a constant amount every
 * packet. A target follower advances a fixed fraction of the remaining error,
 * so successive yaw deltas differ by only a small proportion of their size.
 * The same is true of a solver that ramps its speed gradually: packet-to-packet
 * acceleration is smooth and relative.
 *
 * A hand is different. Wrist and finger corrections, braking, and small
 * overshoots make adjacent yaw deltas jump by a large fraction of their value,
 * even while the overall flick is smooth. The useful measurement is therefore
 * not the distribution of yaw speed, but how much that speed is allowed to
 * change from one rotation packet to the next:
 *
 *     r[i] = |dYaw[i] - dYaw[i-1]| / max(dYaw[i], dYaw[i-1])
 *
 * Averaged over the 120 rotation packets before an attack, r is near zero for
 * aim that changes speed in tiny proportional steps and high for human aim.
 * The ratio is dimensionless, so mouse sensitivity and the client's rotation
 * quantum cancel out. Pairs where both yaw deltas are zero are ignored; the
 * mean yaw and pitch floors reject windows that contain no real combat aim.
 *
 * A window requires mean r < 0.40, mean yaw > 0.5 degrees and mean pitch > 0.3
 * degrees. Two such attack windows are needed to flag, with the buffer losing
 * half a strike on a miss. Attacks with no new rotation since the previous
 * evaluation cannot reuse the same window.
 *
 * condensed-legit.csv: 0/320 full windows hit. The lowest mean r is 0.4648,
 * with p1 0.4903 and median 0.5797.
 * condensed-hacker.csv: 40/111 full windows hit and the check flags 17 times;
 * the first flag lands on the ninth attack.
 */
public class HeuristicV extends Check {

    private static final boolean DEBUG = false;

    private static final int WINDOW = 120;
    private static final double MIN_YAW_MEAN = 0.5;
    private static final double MIN_PITCH_MEAN = 0.3;
    private static final double MAX_RELATIVE_CHANGE = 0.40;

    private static final double DECAY = 0.5;
    private static final double EPSILON = 1e-9;

    Deque<Double> yawDeltas = new ArrayDeque<>();
    Deque<Double> pitchDeltas = new ArrayDeque<>();

    private long rotationSerial = 0;
    private long lastEvaluatedSerial = -1;

    public HeuristicV() {
        super("Aim", "V", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {
            evaluate();
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw == -9e9f || dPitch == -9e9f) return;

        yawDeltas.addLast((double) dYaw);
        pitchDeltas.addLast((double) dPitch);

        while (yawDeltas.size() > WINDOW) yawDeltas.removeFirst();
        while (pitchDeltas.size() > WINDOW) pitchDeltas.removeFirst();

        rotationSerial++;
    }

    private void evaluate() {

        if (yawDeltas.size() < WINDOW || pitchDeltas.size() < WINDOW) {
            decreaseBuffer(DECAY);
            return;
        }

        // An attack sent without a new rotation packet must not grade the same
        // window again and turn one smooth episode into two strikes.
        if (rotationSerial == lastEvaluatedSerial) {
            decreaseBuffer(DECAY);
            return;
        }

        lastEvaluatedSerial = rotationSerial;

        double yawMean = mean(yawDeltas);
        double pitchMean = mean(pitchDeltas);

        if (yawMean < MIN_YAW_MEAN || pitchMean < MIN_PITCH_MEAN) {
            decreaseBuffer(DECAY);
            return;
        }

        double relativeChange = meanRelativeChange(yawDeltas);

        boolean hit = relativeChange < MAX_RELATIVE_CHANGE;

        if (DEBUG) {
            debug("local aim acceleration observe change=" + relativeChange
                    + " yawMean=" + yawMean
                    + " pitchMean=" + pitchMean
                    + " buffer=" + getBuffer());
        }

        if (!hit) {
            decreaseBuffer(DECAY);
            return;
        }

        increaseBuffer(1);

        if (getBuffer() >= 6) {
            flag("Smooth relative aim acceleration. change=" + relativeChange
                    + " yawMean=" + yawMean
                    + " pitchMean=" + pitchMean
                    + " buffer=" + getBuffer());
            resetBuffer();
        }

    }

    private double mean(Deque<Double> values) {

        double total = 0;

        for (double value : values) total += value;

        return total / values.size();
    }

    /**
     * Mean relative change between adjacent yaw deltas. A pair of stationary
     * yaw packets is skipped because its ratio is undefined, not because the
     * aim is smooth. Returning 1 when no pair moved keeps an all-idle window
     * from becoming a hit.
     */
    private double meanRelativeChange(Deque<Double> values) {

        double total = 0;
        int pairs = 0;

        double previous = 0;
        boolean hasPrevious = false;

        for (double current : values) {

            if (hasPrevious) {
                double larger = Math.max(previous, current);

                if (larger > EPSILON) {
                    total += Math.abs(current - previous) / larger;
                    pairs++;
                }
            }

            previous = current;
            hasPrevious = true;
        }

        return pairs == 0 ? 1.0 : total / pairs;
    }

}
