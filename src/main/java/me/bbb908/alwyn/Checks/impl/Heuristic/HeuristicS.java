package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

public class HeuristicS extends Check {

    public HeuristicS() {
        super("Aim", "S", CheckType.Heuristic, 6, CheckStatus.Experimental);
    }

    // idle threshold: both deltas under this are considered "resting" aim
    private static final float SMALL = 0.8f;
    // the flick magnitudes that count as a snap
    private static final float SNAP_YAW = 25f;
    private static final float SNAP_PITCH = 20f;

    int idleRun = 0;
    int lastIdleRun = 0; // idle-run length that armed the current snap
    int framesPending = 0; // snap fired, waiting for the follow-up attack (<=3 packets)

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {

            if (framesPending > 0) {
                framesPending = 0;
                increaseBuffer(1.25);

                if (getBuffer() >= 3) {
                    flag("Idle snap -> attack. idleRun=" + lastIdleRun + " buffer=" + getBuffer());
                    resetBuffer();
                }
            }

            idleRun = 0;
        }

        // the snap's strike window expires once three packets have gone by
        if (framesPending > 0) framesPending--;

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) {
            return;
        }

        float dYaw = getProfile().getRotationPacker().deltaYaw;
        float dPitch = getProfile().getRotationPacker().deltaPitch;

        if (dYaw == -9e9f || dPitch == -9e9f) return;

        boolean snap = dYaw >= SNAP_YAW || dPitch >= SNAP_PITCH;

        if (snap) {
            if (idleRun >= 6) {
                lastIdleRun = idleRun;
                framesPending = 3; // attack must appear within the next 3 packets
            }
            idleRun = 0;
        } else if (dYaw < SMALL && dPitch < SMALL) {
            idleRun++;
        } else {
            idleRun = 0;
        }

        decreaseBuffer(0.005);
    }

}
