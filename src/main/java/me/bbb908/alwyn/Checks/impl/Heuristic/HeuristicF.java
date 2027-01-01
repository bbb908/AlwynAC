package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

public class HeuristicF extends Check {

    private static final double GCD_TOLERANCE = 1E-4;

    public HeuristicF() {
        super("Aim", "F", CheckType.Heuristic, 3, CheckStatus.Experimental);
    }

    int rotationPacketTicks = 0;
    boolean shouldCancel = false;
    private float lastDeltaPitch = 0f;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {
            if (shouldCancel) event.setCancelled(true);
            rotationPacketTicks = 20;
        }

        if (PacketCategoryUtil.isRotationPacket(event.getPacketType())) {

            float deltaPitch = getProfile().getRotationPacker().deltaPitch;

            if (rotationPacketTicks > 0 && deltaPitch > 0.1f) {
                rotationPacketTicks--;

                double gcd = getGcd(deltaPitch, lastDeltaPitch);

                if (gcd > 1e-4) {
                    double steps = deltaPitch / gcd;
                    double error = Math.abs(steps - Math.round(steps));
                    boolean validGridAlignment = error < 0.501;

                    if (!validGridAlignment) {
                        flag("[GCD] GridError: " + error);
                        shouldCancel = true;
                    } else {
                        if(shouldCancel && rotationPacketTicks % 5 == 0) shouldCancel = false;
                    }
                }

                this.lastDeltaPitch = deltaPitch;

            } else if (rotationPacketTicks <= 0 && shouldCancel) {
                shouldCancel = false;
            }
        }
    }

    private double getGcd(double a, double b) {
        if (a < b) return getGcd(b, a);
        if (Math.abs(b) < GCD_TOLERANCE) return a;
        return getGcd(b, a - Math.floor(a / b) * b);
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        rotationPacketTicks = 0;
        shouldCancel = false;
        lastDeltaPitch = 0f;
    }
}