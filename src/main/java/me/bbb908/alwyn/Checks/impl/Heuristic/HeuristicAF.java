package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * HeuristicAG - Whole-degree quantized steps.
 *
 * Packet aim solutions often work in rounded degrees: the cheat computes a
 * target angle, rounds it to a whole degree and sends the difference. The
 * resulting deltas sit exactly on the 1-degree integer grid instead of on the
 * player's mouse-sensitivity lattice, which is an arbitrary float quantum
 * derived from the client sensitivity.
 *
 * V already checks whether pitch deltas fit the learned mouse lattice. This
 * check looks for the other artifact: almost every delta in the window being
 * an exact integer. A vanilla client only lands on integers by coincidence
 * (or with an implausibly coarse sensitivity), so a whole window of integer
 * steps is a rounding signature rather than human input.
 *
 * At each attack the last 20 rotation deltas are graded per axis. At least 12
 * meaningful deltas must exist, and at least 18 of them must be within 0.002
 * degrees of an integer. One quantized axis starts the buffer; both axes (or
 * the same axis on two attacks) flag.
 *
 * Legit margin: the worst axis window in condensed-legit.csv puts 3.4% of its
 * deltas near an integer, against the 90% requirement.
 */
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

}
