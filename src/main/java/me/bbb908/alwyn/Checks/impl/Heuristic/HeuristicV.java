package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.Deque;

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
            /*flag("Smooth relative aim acceleration. change=" + relativeChange
                    + " yawMean=" + yawMean
                    + " pitchMean=" + pitchMean
                    + " buffer=" + getBuffer());*/
            resetBuffer();
        }

    }

    private double mean(Deque<Double> values) {

        double total = 0;

        for (double value : values) total += value;

        return total / values.size();
    }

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

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yawDeltas.clear();
        pitchDeltas.clear();
        rotationSerial = 0;
        lastEvaluatedSerial = -1;
    }

}
