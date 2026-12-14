package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * HeuristicAI - Alternating aim jitter.
 *
 * "Humanized" aim and jitter macros superimposed on a solver alternate the
 * rotation offset every tick: the view moves a little too far, then a little
 * too short, then too far again. On the packet stream this shows up as the
 * first difference of the packet deltas (the angular acceleration) changing
 * sign almost every packet even while the aim is still tracking the target.
 *
 * Human aim has reversals too, but they are sparse corrective twitches on top
 * of a smooth stroke. In the 20 rotation packets before an attack in
 * condensed-legit.csv, the largest acceleration reversal count is 15 on yaw
 * and 13 on pitch. A per-tick jitter reverses 18 or 19 times out of 19 possible
 * transitions on both axes.
 *
 * A window with at least 17 reversals on one axis and real motion on that axis
 * adds one strike per jittering axis. A both-axis jitter flags that window at
 * once; a yaw-only or pitch-only module needs a second jittering attack window
 * before the buffer reaches the threshold.
 *
 * Legit margin: max reversals 15 (yaw) / 13 (pitch) against the 17 threshold.
 */
public class HeuristicAI extends Check {

    private static final boolean DEBUG = false;

    private static final int WINDOW = 20;
    private static final double MIN_MEAN = 0.5;
    private static final double EPSILON = 0.05;
    private static final int REVERSALS = 17;

    private static final double DECAY = 0.5;

    Deque<Double> yawDeltas = new ArrayDeque<>();
    Deque<Double> pitchDeltas = new ArrayDeque<>();

    public HeuristicAI() {
        super("Aim", "AI", CheckType.Heuristic, 6, CheckStatus.Experimental);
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
    }

    private void evaluate() {

        if (yawDeltas.size() < WINDOW || pitchDeltas.size() < WINDOW) {
            decreaseBuffer(DECAY);
            return;
        }

        boolean yawJitter = isJittering(yawDeltas);
        boolean pitchJitter = isJittering(pitchDeltas);

        int hits = (yawJitter ? 1 : 0) + (pitchJitter ? 1 : 0);

        if (hits > 0) {
            increaseBuffer(hits);

            if (DEBUG) {
                debug("jitter observe yaw=" + yawJitter + " pitch=" + pitchJitter
                        + " yawReversals=" + reversals(yawDeltas)
                        + " pitchReversals=" + reversals(pitchDeltas)
                        + " buffer=" + getBuffer());
            }

            if (getBuffer() >= 2) {
                flag("Alternating aim jitter. yaw=" + yawJitter + " pitch=" + pitchJitter
                        + " buffer=" + getBuffer());
                resetBuffer();
            }
        } else {
            decreaseBuffer(DECAY);
        }

    }

    private boolean isJittering(Deque<Double> deltas) {

        double total = 0;

        for (double delta : deltas) total += delta;

        if (total / deltas.size() < MIN_MEAN) return false;

        return reversals(deltas) >= REVERSALS;
    }

    private int reversals(Deque<Double> deltas) {

        int reversals = 0;
        int lastSign = 0;
        double previous = -9e9;

        for (double current : deltas) {

            if (previous == -9e9) {
                previous = current;
                continue;
            }

            double acceleration = current - previous;
            previous = current;

            if (Math.abs(acceleration) <= EPSILON) continue;

            int sign = acceleration > 0 ? 1 : -1;

            if (lastSign != 0 && sign != lastSign) reversals++;

            lastSign = sign;
        }

        return reversals;
    }

}
