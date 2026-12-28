package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayDeque;
import java.util.Deque;

public class HeuristicW extends Check {

    private static final boolean DEBUG = false;

    private static final double QUIET = 2.0;
    private static final int QUIET_PACKETS = 4;
    private static final double SNAP_YAW = 10.0;
    private static final double SNAP_PITCH = 8.0;
    private static final int ARM_PACKETS = 3;

    private static final double STRIKE = 1.5;
    private static final double DECAY = 0.5;

    Deque<Double> yawDeltas = new ArrayDeque<>();
    Deque<Double> pitchDeltas = new ArrayDeque<>();

    int armed = 0;

    public HeuristicW() {
        super("Aim", "W", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {
            boolean hit = armed > 0;
            armed = 0;

            if (hit) {
                increaseBuffer(STRIKE);

                if (DEBUG) debug("pre-hit snap strike. buffer=" + getBuffer());

                if (getBuffer() >= 3) {
                    flag("Pre-hit snap. buffer=" + getBuffer());
                    resetBuffer();
                }
            } else {
                decreaseBuffer(DECAY);
            }

        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) {
            if (armed > 0) armed--;
            return;
        }

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw == -9e9f || dPitch == -9e9f) return;

        boolean quietBefore = hasQuietWindow();
        boolean snap = dYaw >= SNAP_YAW || dPitch >= SNAP_PITCH;

        if (DEBUG && snap) {
            debug("snap observe dy=" + dYaw + " dp=" + dPitch
                    + " quietBefore=" + quietBefore + " armed=" + armed + " buffer=" + getBuffer());
        }

        if (quietBefore && snap) {
            armed = ARM_PACKETS;
        } else if (armed > 0) {
            armed--;
        }

        yawDeltas.addLast((double) dYaw);
        pitchDeltas.addLast((double) dPitch);

        while (yawDeltas.size() > QUIET_PACKETS) yawDeltas.removeFirst();
        while (pitchDeltas.size() > QUIET_PACKETS) pitchDeltas.removeFirst();
    }

    private boolean hasQuietWindow() {

        if (yawDeltas.size() < QUIET_PACKETS || pitchDeltas.size() < QUIET_PACKETS) {
            return false;
        }

        for (double delta : yawDeltas) {
            if (delta >= QUIET) return false;
        }

        for (double delta : pitchDeltas) {
            if (delta >= QUIET) return false;
        }

        return true;
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yawDeltas.clear();
        pitchDeltas.clear();
        armed = 0;
    }

}
