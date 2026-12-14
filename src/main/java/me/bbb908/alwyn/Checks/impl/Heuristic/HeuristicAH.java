package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

/**
 * HeuristicAH - Constant deceleration ramp.
 *
 * Linear aim interpolation decelerates by the same absolute amount every tick
 * while closing the last part of a rotation: delta[n] = delta[n-1] - step. The
 * packet stream therefore has a constant non-zero second difference on an
 * axis for the whole tail of the correction. Eased solvers that use a linear
 * falloff, and scripted "slow down" aim, produce the same signature.
 *
 * Human deceleration is not that regular: the hand ends a flick with a
 * corrective kick and then makes fresh micro-corrections, so second
 * differences change sign or magnitude constantly. In condensed-legit.csv the
 * longest near-constant deceleration chain is 3 deltas on either axis, with
 * steps of 0.4 degrees or more and a 15% acceleration tolerance.
 *
 * A chain of 10 decelerating deltas flags immediately. AA covers geometric
 * (exponential) decay and X covers increasing ramps; this check covers the
 * linear falloff between them.
 *
 * Legit margin: full-pass max chain = 3 on either axis.
 */
public class HeuristicAH extends Check {

    private static final boolean DEBUG = false;

    private static final double MIN_STEP = 0.4;
    private static final double REL_TOLERANCE = 0.15;
    private static final double ABS_TOLERANCE = 0.01;
    private static final int CHAIN = 10;

    private static final double STRIKE = 2.0;

    double[] previous = {-9e9, -9e9};
    double[] previous2 = {-9e9, -9e9};
    int[] run = {0, 0};

    public HeuristicAH() {
        super("Aim", "AH", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) return;

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw == -9e9f || dPitch == -9e9f) return;

        boolean struck = false;

        struck |= advance(0, dYaw);
        struck |= advance(1, dPitch);

        if (struck) {
            increaseBuffer(STRIKE);

            if (DEBUG) {
                debug("linear deceleration observe yawRun=" + run[0] + " pitchRun=" + run[1]
                        + " buffer=" + getBuffer());
            }

            if (getBuffer() >= 2) {
                flag("Constant deceleration aim. yawRun=" + run[0] + " pitchRun=" + run[1]
                        + " buffer=" + getBuffer());
                resetBuffer();
            }
        }

    }

    private boolean advance(int axis, double current) {

        boolean struck = false;

        if (current < MIN_STEP) {
            run[axis] = 0;
        } else {
            double last = previous[axis];
            double beforeLast = previous2[axis];

            boolean constantDeceleration = last != -9e9 && beforeLast != -9e9
                    && last >= MIN_STEP && beforeLast >= MIN_STEP
                    && current < last && last < beforeLast
                    && Math.abs((last - beforeLast) - (current - last))
                    <= Math.max(REL_TOLERANCE * Math.max(last, 1.0), ABS_TOLERANCE);

            run[axis] = constantDeceleration ? run[axis] + 1 : 1;

            if (run[axis] >= CHAIN) {
                run[axis] = 0;
                struck = true;
            }
        }

        previous2[axis] = previous[axis];
        previous[axis] = current;

        return struck;
    }

}
