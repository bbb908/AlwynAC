package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

public class HeuristicQ extends Check {

    // ---- tunables (collect real data before trusting these) ----
    private static final int WINDOW = 40;            // samples per window
    private static final int EVAL_INTERVAL = 10;    // re-evaluate every N new samples
    private static final int COMBAT_TICKS = 40;     // rotation packets after an attack we keep sampling
    private static final double MIN_SD2 = 2.0;      // ignore windows with little movement (degrees)
    private static final double HIGH_RATIO = 0.95;  // circular cloud -> noise / snap
    private static final double LOW_RATIO = 0.04;   // collapsed onto diagonal -> too perfect
    private static final double FLAG_BUFFER = 4.0;

    public HeuristicQ() {
        super("Aim", "Q", CheckType.Heuristic, 5, CheckStatus.Mitigation);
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

        // packer not primed yet
        if (rp.deltaYaw == -9e9f || rp.lastDeltaYaw == -9e9f) return;

        if (combatTicks <= 0) {
            // out of combat: drop stale data so windows never span two fights
            if (yaw.size > 0) { yaw.clear(); pitch.clear(); sinceEval = 0; }
            decreaseBuffer(0.02);
            return;
        }
        combatTicks--;

        // signed deltas keep direction information, which matters for the plot
        yaw.add(rp.signedDeltaYaw);
        pitch.add(rp.signedDeltaPitch);

        if (yaw.size < WINDOW) return;
        if (++sinceEval < EVAL_INTERVAL) return;
        sinceEval = 0;

        Poincare py = compute(yaw);
        Poincare pp = compute(pitch);

        // Yaw is the primary signal; pitch is too small/quantized in many fights
        if (py.sd2 < MIN_SD2) {
            decreaseBuffer(0.25);
            return;
        }

        boolean tooCircular = py.ratio > HIGH_RATIO;
        boolean tooLinear = py.ratio < LOW_RATIO;

        // pitch corroboration: only counts if pitch actually moved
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

    /** SD1/SD2 of the Poincare plot (x_t, x_t+1) over the window. */
    private static Poincare compute(Window w) {
        int n = w.size - 1; // number of (x_t, x_t+1) pairs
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

    /** Fixed-size ring buffer of doubles, oldest-first indexing. */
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
}