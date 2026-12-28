package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

public class HeuristicX extends Check {

    public HeuristicX() {
        super("Aim", "X", CheckType.Heuristic,6, CheckStatus.Experimental);
    }

    private static final int THRESHOLD = 10;
    private static final double RATIO_CAP = 2.2;
    private static final double MIN_STEP = 0.45;

    int yawRun = 0, pitchRun = 0;
    double yawPrev = -1, pitchPrev = -1;
    boolean yawStruck = false, pitchStruck = false;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) return;

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw != -9e9f) yawRun = advance(yawRun, dYaw, yawPrev);
        if (dPitch != -9e9f) pitchRun = advance(pitchRun, dPitch, pitchPrev);

        yawPrev = dYaw;
        pitchPrev = dPitch;

        boolean extended = false;

        if (yawRun >= THRESHOLD) {
            extended = true;

            if (!yawStruck) {
                increaseBuffer(1);
                if (getBuffer() >= 2) {
                    flag("yaw solver ramp. len=" + yawRun + " buffer=" + getBuffer());
                    resetBuffer();
                }
            }
            yawStruck = true;
        } else yawStruck = false;

        if (pitchRun >= THRESHOLD) {
            extended = true;

            if (!pitchStruck) {
                increaseBuffer(1);

                if (getBuffer() >= 2) {
                    flag("pitch solver ramp. len=" + pitchRun + " buffer=" + getBuffer());
                    resetBuffer();
                }
            }
            pitchStruck = true;
        } else pitchStruck = false;

        if (!extended) decreaseBuffer(0.25);
    }

    private int advance(int run, float cur, double prev) {
        if (cur < MIN_STEP) return 0;
        if (prev < 0) return 1;

        if (cur > prev && cur / prev <= RATIO_CAP) return run + 1;

        return 1;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yawRun = 0;
        pitchRun = 0;
        yawPrev = -1;
        pitchPrev = -1;
        yawStruck = false;
        pitchStruck = false;
    }

}
