package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

public class HeuristicQ extends Check {

    private static final int WINDOW = 40;
    private static final int EVAL_INTERVAL = 10;
    private static final int COMBAT_TICKS = 40;
    private static final double MIN_SD2 = 2.0;
    private static final double HIGH_RATIO = 0.95;
    private static final double LOW_RATIO = 0.04;
    private static final double FLAG_BUFFER = 4.0;

    public HeuristicQ() {
        super("Aim", "Q", CheckType.Heuristic, 5, CheckStatus.Experimental);
    }

    private final Window yaw = new Window(WINDOW);
    private final Window pitch = new Window(WINDOW);

    private int combatTicks = 0;
    private int sinceEval = 0;

    @Override
    public void processPacket(PacketReceiveEvent event) {

        if (PacketCategoryUtil.isAttackPacket(event)) {
            combatTicks = COMBAT_TICKS;
            return;
        }

        if (!PacketCategoryUtil.isRotationPacket(event.getPacketType())) return;

        RotationPacker rp = getProfile().getRotationPacker();

        if (rp.deltaYaw == -9e9f || rp.lastDeltaYaw == -9e9f) return;

        if (combatTicks <= 0) {
            if (yaw.size > 0) { yaw.clear(); pitch.clear(); sinceEval = 0; }
            decreaseBuffer(0.02);
            return;
        }
        combatTicks--;

        yaw.add(rp.signedDeltaYaw);
        pitch.add(rp.signedDeltaPitch);

        if (yaw.size < WINDOW) return;
        if (++sinceEval < EVAL_INTERVAL) return;
        sinceEval = 0;

        Poincare py = compute(yaw);
        Poincare pp = compute(pitch);

        if (py.sd2 < MIN_SD2) {
            decreaseBuffer(0.25);
            return;
        }

        boolean tooCircular = py.ratio > HIGH_RATIO;
        boolean tooLinear = py.ratio < LOW_RATIO;

        boolean pitchMoved = pp.sd2 > 0.5;
        boolean pitchSuspicious = pitchMoved && (pp.ratio > HIGH_RATIO || pp.ratio < LOW_RATIO);

        if (tooCircular || tooLinear) {
            double weight = pitchSuspicious ? 2.0 : 1.0;
            if (increaseBuffer(weight) >= FLAG_BUFFER) {
                flag(String.format("yawRatio=%.3f sd1=%.2f sd2=%.2f pitchRatio=%.3f",
                        py.ratio, py.sd1, py.sd2, pp.ratio));
                resetBuffer();
            }
        } else {
            decreaseBuffer(0.5);
        }
    }

    private static Poincare compute(Window w) {
        int n = w.size - 1;
        double sqrt2 = Math.sqrt(2.0);

        double meanDiff = 0, meanSum = 0;
        for (int i = 0; i < n; i++) {
            double x = w.get(i), y = w.get(i + 1);
            meanDiff += (y - x) / sqrt2;
            meanSum += (y + x) / sqrt2;
        }
        meanDiff /= n;
        meanSum /= n;

        double varDiff = 0, varSum = 0;
        for (int i = 0; i < n; i++) {
            double x = w.get(i), y = w.get(i + 1);
            double d = (y - x) / sqrt2 - meanDiff;
            double s = (y + x) / sqrt2 - meanSum;
            varDiff += d * d;
            varSum += s * s;
        }

        Poincare p = new Poincare();
        p.sd1 = Math.sqrt(varDiff / (n - 1));
        p.sd2 = Math.sqrt(varSum / (n - 1));
        p.ratio = p.sd2 < 1e-9 ? 0 : p.sd1 / p.sd2;
        return p;
    }

    private static class Poincare {
        double sd1, sd2, ratio;
    }

    private static class Window {
        final double[] data;
        int head = 0, size = 0;

        Window(int cap) { data = new double[cap]; }

        void add(double v) {
            data[(head + size) % data.length] = v;
            if (size < data.length) size++;
            else head = (head + 1) % data.length;
        }

        double get(int i) { return data[(head + i) % data.length]; }

        void clear() { head = 0; size = 0; }
    }

    @Override
    public void resetForRespawn() {
        super.resetForRespawn();
        yaw.clear();
        pitch.clear();
        combatTicks = 0;
        sinceEval = 0;
    }
}