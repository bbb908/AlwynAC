package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

public class HeuristicAB extends Check {

    private static final boolean DEBUG = false;

    private static final double MIN_STEP = 0.5;
    private static final double TOLERANCE = 0.08;
    private static final int RUN = 10;
    private static final int OBSERVE = 6;

    private static final double STRIKE = 2.0;
    private static final double DECAY = 0.1;

    int ratioRun = 0;
    double referenceRatio = -1;
    boolean armed = false;

    public HeuristicAB() {
        super("Aim", "AB", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;
        float lastYaw = getProfile().getRotationPacker().lastDeltaYaw;
        float lastPitch = getProfile().getRotationPacker().lastDeltaPitch;

        if (dYaw == -9e9f || dPitch == -9e9f) return;

        boolean struck = false;

        if (lastYaw == -9e9f || lastPitch == -9e9f
                || dYaw < MIN_STEP || dPitch < MIN_STEP
                || lastYaw < MIN_STEP || lastPitch < MIN_STEP) {

            ratioRun = 0;
            referenceRatio = -1;
            armed = false;

        } else {

            double ratio = (double) dYaw / dPitch;

            if (referenceRatio < 0
                    || Math.abs(ratio - referenceRatio) <= TOLERANCE * Math.max(ratio, referenceRatio)) {
                if (referenceRatio < 0) referenceRatio = ratio;
                ratioRun++;
            } else {
                ratioRun = 1;
                referenceRatio = ratio;
            }

            if (ratioRun >= RUN && !armed) {
                armed = true;
                increaseBuffer(STRIKE);
                struck = true;
            } else if (ratioRun < RUN) {
                armed = false;
            }
        }

        if (DEBUG && ratioRun >= OBSERVE) {
            debug("ratio observe run=" + ratioRun + " ratio=" + referenceRatio + " buffer=" + getBuffer());
        }

        if (!struck) decreaseBuffer(DECAY);

        if (getBuffer() >= 2) {
            flag("Constant angular ratio. run=" + ratioRun + " ratio=" + referenceRatio
                    + " buffer=" + getBuffer());
            resetBuffer();
        }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        ratioRun = 0;
        referenceRatio = -1;
        armed = false;
    }

}
