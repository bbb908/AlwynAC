package me.bbb908.alwyn.Checks.impl.Heuristic;

import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import me.bbb908.alwyn.Checks.Check;
import me.bbb908.alwyn.Checks.CheckStatus;
import me.bbb908.alwyn.Checks.CheckType;
import me.bbb908.alwyn.Util.CheckCategories.PacketCategoryUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * HeuristicAF - Replayed attack-window profile.
 *
 * Scripted aim and recorded aim paths do not have to repeat their exact
 * packet values to be recognisable: the shape of the rotation curve (slow
 * start, fast middle, slow finish) repeats between attack windows even when
 * the script scales it up or down or adds small timing noise. Z catches
 * row-for-row replays; this check catches the scaled/jittered copy that Z
 * misses because the magnitudes no longer line up.
 *
 * At each attack the current rotation window is compared with the previous
 * one using Pearson correlation per axis. Windows must be similar in length
 * and carry real motion on both axes. Both axes must correlate at 0.80 or
 * more, because a vector aim solution drives yaw and pitch from the same
 * progress curve.
 *
 * Legit margin: across 133 comparable window pairs in condensed-legit.csv the
 * highest yaw correlation is 0.837 and the highest pitch correlation is 0.576,
 * but no pair reaches 0.60 on both axes at once. Two correlated windows flag.
 */
public class HeuristicAE extends Check {

    private static final boolean DEBUG = false;

    private static final int MIN_WINDOW = 12;
    private static final double MIN_MOTION = 20.0;
    private static final double CORRELATION = 0.80;

    private static final double STRIKE = 1.5;
    private static final double DECAY = 0.5;

    List<double[]> previousWindow = new ArrayList<>();
    List<double[]> currentWindow = new ArrayList<>();

    public HeuristicAE() {
        super("Aim", "AE", CheckType.Heuristic, 6, CheckStatus.Experimental);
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

        currentWindow.add(new double[]{dYaw, dPitch});
    }

    private void evaluate() {

        double similarity = grade(previousWindow, currentWindow);

        if (DEBUG && similarity >= 0.50) {
            debug("profile similarity=" + similarity + " rows=" + currentWindow.size()
                    + " buffer=" + getBuffer());
        }

        if (similarity >= CORRELATION) {
            increaseBuffer(STRIKE);

            if (getBuffer() >= 3) {
                flag("Replayed aim profile. correlation=" + similarity
                        + " rows=" + currentWindow.size() + " buffer=" + getBuffer());
                resetBuffer();
            }
        } else {
            decreaseBuffer(DECAY);
        }

        previousWindow = currentWindow;
        currentWindow = new ArrayList<>();

        if (previousWindow.size() < MIN_WINDOW) previousWindow = new ArrayList<>();
    }

    /**
     * Returns the weaker of the two axis correlations, so a window only scores
     * when yaw and pitch both repeat their shape. Zero when either window is
     * too short, mis-sized, too still, or has no variance to correlate.
     */
    private double grade(List<double[]> previous, List<double[]> current) {

        if (previous == null || current == null) return 0;
        if (previous.size() < MIN_WINDOW || current.size() < MIN_WINDOW) return 0;

        int sizeTolerance = Math.max(2, previous.size() / 10);
        if (Math.abs(previous.size() - current.size()) > sizeTolerance) return 0;

        double previousYawMotion = motion(previous, 0);
        double previousPitchMotion = motion(previous, 1);
        double currentYawMotion = motion(current, 0);
        double currentPitchMotion = motion(current, 1);

        if (previousYawMotion < MIN_MOTION || previousPitchMotion < MIN_MOTION
                || currentYawMotion < MIN_MOTION || currentPitchMotion < MIN_MOTION) {
            return 0;
        }

        double yawCorrelation = correlation(previous, current, 0);
        double pitchCorrelation = correlation(previous, current, 1);

        return Math.min(yawCorrelation, pitchCorrelation);
    }

    private double motion(List<double[]> window, int axis) {
        double total = 0;

        for (double[] row : window) total += row[axis];

        return total;
    }

    private double correlation(List<double[]> first, List<double[]> second, int axis) {

        double firstMean = 0;
        double secondMean = 0;

        for (double[] row : first) firstMean += row[axis];
        for (double[] row : second) secondMean += row[axis];

        firstMean /= first.size();
        secondMean /= second.size();

        double firstVariance = 0;
        double secondVariance = 0;
        double covariance = 0;

        int size = Math.min(first.size(), second.size());

        for (int i = 0; i < size; i++) {
            double a = first.get(i)[axis] - firstMean;
            double b = second.get(i)[axis] - secondMean;

            firstVariance += a * a;
            secondVariance += b * b;
            covariance += a * b;
        }

        if (firstVariance <= 1e-12 || secondVariance <= 1e-12) return 0;

        return covariance / Math.sqrt(firstVariance * secondVariance);
    }

}
