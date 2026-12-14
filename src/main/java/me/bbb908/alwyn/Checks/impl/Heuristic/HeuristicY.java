package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * HeuristicY - Controller cycling.
 *
 * Aim solutions that lock a target through overshoot-and-correct behaviour
 * are bang-bang controllers: the packet deltas flip between two (or three)
 * fixed step sizes for as long as the controller chases the target. Jitter
 * macros behave identically, cycling a small programmed amplitude.
 *
 * A human wrist cannot superimpose an exact alternating pattern on a live
 * fight: it never reproduces two step sizes to within the data tolerance
 * more than a couple of packets in a row. The longest alternating pair in
 * condensed-legit.csv is 4 packets on every axis, with no magnitude floor,
 * while oscillating controllers pulse through the same value pair for the
 * whole engagement.
 *
 * Two period lengths are tracked per axis (pair cycle over 2 deltas, triple
 * cycle over 3) across a LOOKBACK ring of rotation deltas. Every packet whose
 * cycle chain crosses THRESHOLD lands a strike in the buffer, which flags at
 * two strikes, so sustained cycling reports continuously while brief legit
 * wobble (max 4 deep) can never reach the threshold at all.
 *
 * Legit margin: full-pass max cycle = 4 on both axes, no magnitude floor,
 * at 0.035 absolute (+1.5% relative) cycling tolerance.
 */
public class HeuristicY extends Check {

    public HeuristicY() {
        super("Aim", "Y", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

    // Calibration output for release builds: leaves per-cycle observations in
    // the console when investigating. Verified silent on the legit corpus (no
    // cycle there passes 4; the observe line prints from 6).
    private static final boolean DEBUG = false;

    private static final int THRESHOLD = 10;
    private static final int LOOKBACK = 24;
    private static final int OBSERVE = 6;
    private static final int[] PERIODS = {2, 3};
    private static final double ABS_TOL = 0.035;
    private static final double REL_TOL = 0.015;

    Deque<Double> yawWindow = new ArrayDeque<>();
    Deque<Double> pitchWindow = new ArrayDeque<>();

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (System.currentTimeMillis() - getProfile().getMovementPacker().lastTeleport < 2000) return;

        if (PacketCategoryUtil.isAttackPacket(event)) return;

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw != -9e9f) yawWindow.addLast((double) dYaw);
        if (dPitch != -9e9f) pitchWindow.addLast((double) dPitch);
        while (yawWindow.size() > LOOKBACK) yawWindow.removeFirst();
        while (pitchWindow.size() > LOOKBACK) pitchWindow.removeFirst();

        int yawCycle = longestCycle(yawWindow);
        int pitchCycle = longestCycle(pitchWindow);

        boolean extended = false;

        // calibration output: lets you read the observed cycle lengths on a replay
        if (DEBUG && yawCycle >= OBSERVE) debug("yaw cycle observe len=" + yawCycle);
        if (DEBUG && pitchCycle >= OBSERVE) debug("pitch cycle observe len=" + pitchCycle);

        if (yawCycle >= THRESHOLD) {
            extended = true;

            increaseBuffer(1);
            if (DEBUG) debug("yaw cycle strike len=" + yawCycle + " buffer=" + getBuffer());

            if (getBuffer() >= 2) {
                flag("yaw controller cycling. len=" + yawCycle + " buffer=" + getBuffer());
                resetBuffer();
            }
        }

        if (pitchCycle >= THRESHOLD) {
            extended = true;

            increaseBuffer(1);
            if (DEBUG) debug("pitch cycle strike len=" + pitchCycle + " buffer=" + getBuffer());

            if (getBuffer() >= 2) {
                flag("pitch controller cycling. len=" + pitchCycle + " buffer=" + getBuffer());
                resetBuffer();
            }
        }

        if (!extended) decreaseBuffer(0.25);

        return;
    }

    /**
     * Cycle chain built backwards from the newest delta: the stream cycles
     * with period p when values offset by p agree inside the cycling
     * tolerance (no magnitude floor - sub-degree exact oscillations cycle
     * machine exactly too; the legit corpus tops out at 4 with those kept in).
     */
    private int longestCycle(Deque<Double> window) {
        List<Double> vals = new ArrayList<>(window);
        int best = 1;

        for (int period : PERIODS) {
            int run = 1;
            int idx = vals.size() - 1;

            while (idx - period >= 0) {
                double newer = vals.get(idx);
                double older = vals.get(idx - period);

                double tol = Math.max(ABS_TOL, REL_TOL * Math.max(newer, older));
                if (Math.abs(newer - older) > tol) break;

                run++;
                idx -= period;
            }

            if (run > best) best = run;
        }

        return best;
    }

}
