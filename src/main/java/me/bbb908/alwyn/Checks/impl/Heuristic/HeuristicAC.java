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

public class HeuristicAC extends Check {

    private static final boolean DEBUG = false;

    private static final int WINDOW = 20;
    private static final int MAX_FLIPS = 3;
    private static final double MIN_MOTION = 3.0;
    private static final double ACCEL_EPSILON = 0.1;
    private static final double CAP = 90.0;
    private static final int MIN_SIGNIFICANT = 8;

    private static final double STRIKE = 1.0;
    private static final double DECAY = 0.5;

    Deque<Double> yawWindow = new ArrayDeque<>();
    Deque<Double> pitchWindow = new ArrayDeque<>();

    public HeuristicAC() {
        super("Aim", "AC", CheckType.Heuristic, 6, CheckStatus.Experimental);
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

        yawWindow.addLast(Math.min((double) dYaw, CAP));
        pitchWindow.addLast(Math.min((double) dPitch, CAP));

        while (yawWindow.size() > WINDOW) yawWindow.removeFirst();
        while (pitchWindow.size() > WINDOW) pitchWindow.removeFirst();

        return;
    }

    private void evaluate() {

        if (yawWindow.size() < WINDOW || pitchWindow.size() < WINDOW) {
            decreaseBuffer(DECAY);
            return;
        }

        double meanYaw = getMean(yawWindow);
        double meanPitch = getMean(pitchWindow);

        if (meanYaw + meanPitch < MIN_MOTION) {
            decreaseBuffer(DECAY);
            return;
        }

        int yawFlips = getAccelFlips(yawWindow);
        int pitchFlips = getAccelFlips(pitchWindow);

        if (yawFlips <= MAX_FLIPS && pitchFlips <= MAX_FLIPS) {
            increaseBuffer(STRIKE);

            if (DEBUG) {
                debug("smooth observe yawFlips=" + yawFlips + " pitchFlips=" + pitchFlips
                        + " motion=" + (meanYaw + meanPitch) + " buffer=" + getBuffer());
            }

            if (getBuffer() >= 2) {
                flag("Minimum-jerk aim. yawFlips=" + yawFlips + " pitchFlips=" + pitchFlips
                        + " motion=" + (meanYaw + meanPitch) + " buffer=" + getBuffer());
                resetBuffer();
            }
        } else {
            decreaseBuffer(DECAY);

            if (DEBUG && yawFlips <= MAX_FLIPS + 1 && pitchFlips <= MAX_FLIPS + 1) {
                debug("smooth observe yawFlips=" + yawFlips + " pitchFlips=" + pitchFlips
                        + " motion=" + (meanYaw + meanPitch) + " buffer=" + getBuffer());
            }
        }

    }

    private double getMean(Deque<Double> window) {
        double total = 0;

        for (double value : window) total += value;

        return total / window.size();
    }

    private int getAccelFlips(Deque<Double> window) {

        List<Double> values = new ArrayList<>(window);
        int significant = 0;
        int flips = 0;
        int lastSign = 0;

        for (int i = 1; i < values.size(); i++) {
            double accel = values.get(i) - values.get(i - 1);

            if (Math.abs(accel) <= ACCEL_EPSILON) continue;

            int sign = accel > 0 ? 1 : -1;

            if (lastSign != 0 && sign != lastSign) flips++;

            lastSign = sign;
            significant++;
        }

        if (significant < MIN_SIGNIFICANT) return Integer.MAX_VALUE;

        return flips;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yawWindow.clear();
        pitchWindow.clear();
    }

}
