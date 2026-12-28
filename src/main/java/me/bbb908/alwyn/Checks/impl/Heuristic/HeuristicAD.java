package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.*;

public class HeuristicAD extends Check {

    private static final boolean DEBUG = false;

    private static final int WINDOW = 20;
    private static final double MIN_MEDIAN = 0.6;
    private static final double MAX_MEDIAN = 4.0;
    private static final double REL_TOLERANCE = 0.10;
    private static final double ABS_TOLERANCE = 0.05;
    private static final int CONSENSUS = 16;
    private static final double CAP = 90.0;

    private static final double DECAY = 0.5;

    Deque<Double> yawWindow = new ArrayDeque<>();
    Deque<Double> pitchWindow = new ArrayDeque<>();

    public HeuristicAD() {
        super("Aim", "AD", CheckType.Heuristic, 6, CheckStatus.Experimental);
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

    private boolean evaluate() {

        if (yawWindow.size() < WINDOW || pitchWindow.size() < WINDOW) {
            decreaseBuffer(DECAY);
            return true;
        }

        int yawHits = evaluateAxis(yawWindow);
        int pitchHits = evaluateAxis(pitchWindow);
        int hits = yawHits + pitchHits;

        if (hits > 0) {
            increaseBuffer(hits);

            if (DEBUG) {
                debug("tracking observe yawHits=" + yawHits + " pitchHits=" + pitchHits
                        + " buffer=" + getBuffer());
            }

            if (getBuffer() >= 2) {
                flag("Constant tracking speed. yawHits=" + yawHits + " pitchHits=" + pitchHits
                        + " buffer=" + getBuffer());
                resetBuffer();
                return false;
            }
        } else {
            decreaseBuffer(DECAY);
        }

        return true;
    }

    private int evaluateAxis(Deque<Double> window) {

        List<Double> values = new ArrayList<>(window);
        Collections.sort(values);

        double median = values.get(values.size() / 2);
        if (values.size() % 2 == 0) {
            median = (values.get(values.size() / 2 - 1) + median) / 2.0;
        }

        if (median < MIN_MEDIAN || median > MAX_MEDIAN) return 0;

        double tolerance = Math.max(ABS_TOLERANCE, REL_TOLERANCE * median);
        int agree = 0;

        for (double value : values) {
            if (Math.abs(value - median) <= tolerance) agree++;
        }

        return agree >= CONSENSUS ? 1 : 0;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yawWindow.clear();
        pitchWindow.clear();
    }

}
