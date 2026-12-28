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

public class HeuristicY extends Check {

    public HeuristicY() {
        super("Aim", "Y", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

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

        if (dYaw < 0.5 && dPitch < 0.5) return;

        if (dYaw != -9e9f) yawWindow.addLast((double) dYaw);
        if (dPitch != -9e9f) pitchWindow.addLast((double) dPitch);

        while (yawWindow.size() > LOOKBACK) yawWindow.removeFirst();
        while (pitchWindow.size() > LOOKBACK) pitchWindow.removeFirst();

        int yawCycle = longestCycle(yawWindow);
        int pitchCycle = longestCycle(pitchWindow);

        boolean extended = false;

        if (DEBUG && yawCycle >= OBSERVE) debug("yaw cycle observe len=" + yawCycle);
        if (DEBUG && pitchCycle >= OBSERVE) debug("pitch cycle observe len=" + pitchCycle);

        if (yawCycle >= THRESHOLD) {
            extended = true;

            increaseBuffer(1);
            if (DEBUG) debug("yaw cycle strike len=" + yawCycle + " buffer=" + getBuffer());

            if (getBuffer() >= 2) {
                flag("yaw controller cycling. len=" + yawCycle + " buffer=" + getBuffer());
                mitigateAttack(0.8,500);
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

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yawWindow.clear();
        pitchWindow.clear();
    }

}
