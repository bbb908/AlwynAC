package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayList;
import java.util.List;

public class HeuristicZ extends Check {

    public HeuristicZ() {
        super("Aim", "Z", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

    private static final double STRIKE = 0.45;
    private static final double OBSERVE = 0.30;
    private static final int MIN_WINDOW = 12;
    private static final double MIN_MOTION = 30.0;
    private static final double ABS_TOL = 0.035;
    private static final double REL_TOL = 0.02;

    List<double[]> prevWindow = new ArrayList<>();
    List<double[]> curWindow = new ArrayList<>();

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {
            evaluate();
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw == -9e9f || dPitch == -9e9f) return;

        curWindow.add(new double[]{dYaw, dPitch});
    }

    private void evaluate() {

        double similarity = grade(prevWindow, curWindow);

        if (similarity >= OBSERVE) debug("window similarity=" + similarity + " rows=" + curWindow.size());

        if (similarity >= STRIKE) {
            increaseBuffer(1.5);

            if (getBuffer() >= 3) {
                flag("scripted window replay. similarity=" + similarity + " rows=" + curWindow.size()
                        + " buffer=" + getBuffer());
                resetBuffer();
            }
        } else {
            decreaseBuffer(0.5);
        }

        prevWindow = curWindow;
        curWindow = new ArrayList<>();
        if (prevWindow.size() < MIN_WINDOW) prevWindow = new ArrayList<>();
    }

    private double grade(List<double[]> prev, List<double[]> cur) {
        if (prev == null || cur == null) return 0;
        if (prev.isEmpty() || cur.isEmpty()) return 0;

        int sizeTol = Math.max(2, prev.size() / 10);
        if (Math.abs(prev.size() - cur.size()) > sizeTol) return 0;

        double travel = 0;
        for (double[] row : cur) travel += row[0];
        if (travel < MIN_MOTION) return 0;

        int comparable = Math.min(prev.size(), cur.size());
        int matched = 0;

        for (int i = 0; i < comparable; i++) {
            double dyNow = cur.get(i)[0], dpNow = cur.get(i)[1];
            double dyPrev = prev.get(i)[0], dpPrev = prev.get(i)[1];

            double tolYaw = Math.max(ABS_TOL, REL_TOL * Math.max(dyNow, dyPrev));
            double tolPitch = Math.max(ABS_TOL, REL_TOL * Math.max(dpNow, dpPrev));

            if (Math.abs(dyNow - dyPrev) <= tolYaw && Math.abs(dpNow - dpPrev) <= tolPitch) matched++;
        }

        return comparable == 0 ? 0 : matched / (double) comparable;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        prevWindow.clear();
        curWindow.clear();
    }

}
