package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;
import me.bbb908.alwyn.Util.Math.Collection;

public class HeuristicT extends Check {

    public HeuristicT() {
        super("Aim", "T", CheckType.Heuristic,6, CheckStatus.Experimental);
    }

    private static final double ABS_TOL = 0.035;   // absolute cap for small steps
    private static final double REL_TOL = 0.01;    // 1% relative tolerance for big steps
    private static final double MIN_STEP_YAW = 4.0;
    private static final double MIN_STEP_PITCH = 3.0;
    private static final int WINDOW = 10;
    private static final int CONSENSUS = 9;

    Collection yawSteps = new Collection(WINDOW, true);
    Collection pitchSteps = new Collection(WINDOW, true);

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {
            return;
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw != -9e9f) yawSteps.addItem(dYaw);
        if (dPitch != -9e9f) pitchSteps.addItem(dPitch);

        boolean yawMachine = yawSteps.getListSize() >= WINDOW && isStepping(yawSteps, MIN_STEP_YAW);
        boolean pitchMachine = pitchSteps.getListSize() >= WINDOW && isStepping(pitchSteps, MIN_STEP_PITCH);

        if (yawMachine || pitchMachine) {
            increaseBuffer(0.5);

            if (getBuffer() >= 1.5) {
                flag((yawMachine ? "Yaw" : "Pitch")
                        + " machine stepping. buffer=" + getBuffer());
                yawSteps.clear();
                pitchSteps.clear();
                resetBuffer();
            }
        } else {
            decreaseBuffer(0.25);
        }

    }

    private boolean isStepping(Collection steps, double minStep) {
        java.util.List<Double> vals = steps.getCollectedList();
        if (vals.size() < WINDOW) return false;

        double max = steps.getPeak();
        if (max < minStep) return false;

        // consensus value: the median step keeps one outlier from anchoring the set
        java.util.List<Double> sorted = new java.util.ArrayList<>(vals);
        java.util.Collections.sort(sorted);
        double median = sorted.get(sorted.size() / 2);

        double tol = Math.max(ABS_TOL, REL_TOL * Math.abs(median));

        int agree = 0;
        for (double v : vals) {
            if (Math.abs(v - median) <= tol) agree++;
        }

        return agree >= CONSENSUS;
    }

}
