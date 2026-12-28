package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.Deque;

public class HeuristicAF extends Check {

    private static final boolean DEBUG = false;

    private static final int WINDOW = 20;
    private static final int MIN_VALUES = 12;
    private static final int CONSENSUS = 18;
    private static final double GRID = 1.0;
    private static final double TOLERANCE = 0.002;
    private static final double MIN_VALUE = 0.05;

    private static final double DECAY = 0.5;

    Deque<Double> yawDeltas = new ArrayDeque<>();
    Deque<Double> pitchDeltas = new ArrayDeque<>();

    public HeuristicAF() {
        super("Aim", "AF", CheckType.Heuristic,6, CheckStatus.Experimental);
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

        boolean yawQuantized = isQuantized(yawDeltas);
        boolean pitchQuantized = isQuantized(pitchDeltas);

        int hits = (yawQuantized ? 1 : 0) + (pitchQuantized ? 1 : 0);

        if (hits > 0) {
            increaseBuffer(hits);

            if (DEBUG) {
                debug("quantized observe yaw=" + yawQuantized + " pitch=" + pitchQuantized
                        + " buffer=" + getBuffer());
            }

            if (getBuffer() >= 2) {
                flag("Whole-degree quantized steps. yaw=" + yawQuantized + " pitch=" + pitchQuantized
                        + " buffer=" + getBuffer());
                resetBuffer();
            }
        } else {
            decreaseBuffer(DECAY);
        }
    }

    private boolean isQuantized(Deque<Double> deltas) {

        int valid = 0;
        int quantized = 0;

        for (double delta : deltas) {
            if (delta < MIN_VALUE) continue;

            valid++;

            double remainder = delta % GRID;
            double distance = Math.min(remainder, GRID - remainder);

            if (distance <= TOLERANCE) quantized++;
        }

        return valid >= MIN_VALUES && quantized >= CONSENSUS;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yawDeltas.clear();
        pitchDeltas.clear();
    }

}
