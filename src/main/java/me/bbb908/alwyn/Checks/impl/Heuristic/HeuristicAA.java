package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

public class HeuristicAA extends Check {

    private static final boolean DEBUG = false;

    private static final double MIN_STEP = 0.3;
    private static final double MIN_RATIO = 0.45;
    private static final double MAX_RATIO = 0.97;
    private static final int RUN = 10;
    private static final int OBSERVE = 7;

    private static final double STRIKE = 2.0;
    private static final double DECAY = 0.1;

    int yawRun = 0;
    int pitchRun = 0;
    boolean yawArmed = false;
    boolean pitchArmed = false;

    public HeuristicAA() {
        super("Aim", "AA", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event) && getBuffer() >= 2) {
            event.setCancelled(true);
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw == -9e9f || dPitch == -9e9f) return;

        yawRun = advance(yawRun, dYaw, getProfile().getRotationPacker().lastDeltaYaw);
        pitchRun = advance(pitchRun, dPitch, getProfile().getRotationPacker().lastDeltaPitch);

        boolean struck = false;

        if (yawRun >= RUN && !yawArmed) {
            yawArmed = true;
            increaseBuffer(STRIKE);
            struck = true;
        } else if (yawRun < RUN) {
            yawArmed = false;
        }

        if (pitchRun >= RUN && !pitchArmed) {
            pitchArmed = true;
            increaseBuffer(STRIKE);
            struck = true;
        } else if (pitchRun < RUN) {
            pitchArmed = false;
        }

        if (DEBUG && (yawRun >= OBSERVE || pitchRun >= OBSERVE)) {
            debug("decay observe yawRun=" + yawRun + " pitchRun=" + pitchRun + " buffer=" + getBuffer());
        }

        if (!struck) decreaseBuffer(DECAY);

        if (getBuffer() >= 4) {
            decreaseBuffer(1);
        }

    }

    private int advance(int run, float current, float previous) {

        if (previous == -9e9f) return current >= MIN_STEP ? 1 : 0;

        if (current < MIN_STEP || previous < MIN_STEP) {
            return current >= MIN_STEP ? 1 : 0;
        }

        double ratio = current / previous;

        if (ratio >= MIN_RATIO && ratio <= MAX_RATIO) {
            return run + 1;
        }

        return current >= MIN_STEP ? 1 : 0;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yawRun = 0;
        pitchRun = 0;
        yawArmed = false;
        pitchArmed = false;
    }

}
