package me.bbb908.alwyn.Engines;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class AimFlashFeatures {

    public static final int FEATURE_COUNT = 127;
    private static final int CHANNEL_FEATURES = 18;
    private static final int GLOBAL_FEATURES = 11;
    private static final int GRID_FEATURES = 8;

    private static final double[] FIXED_GRIDS = {0.01, 0.02, 0.05, 0.1};
    private static final double[] GRIDS = buildGrids();

    private AimFlashFeatures() {
    }

    private static double[] buildGrids() {
        final int count = 16;
        final double min = 0.003;
        final double max = 0.3;
        double[] out = new double[count + 1];
        for (int i = 0; i <= count; i++) {
            out[i] = min * Math.pow(max / min, i / (double) count);
        }
        return out;
    }

    public static double[] extract(float[] deltaYaw, float[] deltaPitch, float[] accelYaw, float[] accelPitch) {
        int n = deltaYaw.length;
        double[] dy = new double[n];
        double[] dp = new double[n];
        double[] ay = new double[n];
        double[] ap = new double[n];
        for (int i = 0; i < n; i++) {
            dy[i] = deltaYaw[i];
            dp[i] = deltaPitch[i];
            ay[i] = accelYaw[i];
            ap[i] = accelPitch[i];
        }
        return extract(dy, dp, ay, ap);
    }

    public static double[] extract(double[] rawDy, double[] rawDp, double[] rawAy, double[] rawAp) {
        int n = rawDy.length;
        if (n == 0 || rawDp.length != n || rawAy.length != n || rawAp.length != n) {
            throw new IllegalArgumentException("Rotation channels must have the same non-zero length");
        }

        double[] dy = new double[n];
        double[] dp = new double[n];
        double[] ay = new double[n];
        double[] ap = new double[n];
        for (int i = 0; i < n; i++) {
            dy[i] = safeNumber(rawDy[i]);
            dp[i] = safeNumber(rawDp[i]);
            ay[i] = safeNumber(rawAy[i]);
            ap[i] = safeNumber(rawAp[i]);
        }

        double[] mag = new double[n];
        double[] amag = new double[n];
        for (int i = 0; i < n; i++) {
            mag[i] = Math.hypot(dy[i], dp[i]);
            amag[i] = Math.hypot(ay[i], ap[i]);
        }

        double[] out = new double[FEATURE_COUNT];
        int pos = 0;
        pos = channelFeatures(dy, out, pos);
        pos = channelFeatures(dp, out, pos);
        pos = channelFeatures(ay, out, pos);
        pos = channelFeatures(ap, out, pos);
        pos = channelFeatures(mag, out, pos);
        pos = channelFeatures(amag, out, pos);

        double[] jerk = new double[n];
        int zeroMag = 0;
        int bothZero = 0;
        for (int i = 0; i < n; i++) {
            jerk[i] = amag[i] / (mag[i] + 1e-6);
            if (mag[i] < 1e-6) zeroMag++;
            if (Math.abs(dy[i]) < 1e-6 && Math.abs(dp[i]) < 1e-6) bothZero++;
        }

        out[pos++] = correlation(dy, dp);
        out[pos++] = correlation(ay, ap);
        out[pos++] = correlation(dy, ay);
        out[pos++] = correlation(dp, ap);
        out[pos++] = mean(mag);
        out[pos++] = std(mag, mean(mag));
        out[pos++] = mean(amag);
        out[pos++] = std(amag, mean(amag));
        out[pos++] = mean(jerk);
        out[pos++] = zeroMag / (double) n;
        out[pos++] = bothZero / (double) n;

        double[] all = new double[4 * n];
        int allCount = 0;
        double[][] channels = {dy, dp, ay, ap};
        for (double[] values : channels) {
            for (int i = 0; i < n; i++) {
                double v = Math.abs(values[i]);
                if (v > 1e-7) all[allCount++] = v;
            }
        }
        pos = gridFeatures(all, allCount, out, pos);

        if (pos != FEATURE_COUNT) {
            throw new IllegalStateException("Feature count mismatch: expected " + FEATURE_COUNT + ", got " + pos);
        }
        for (int i = 0; i < out.length; i++) {
            if (!Double.isFinite(out[i])) out[i] = 0.0;
        }
        return out;
    }

    private static double safeNumber(double value) {
        if (!Double.isFinite(value)) return 0.0;
        if (value > 1e6) return 1e6;
        if (value < -1e6) return -1e6;
        return value;
    }

    private static double mean(double[] values) {
        double sum = 0.0;
        for (double value : values) sum += value;
        return values.length == 0 ? 0.0 : sum / values.length;
    }

    private static double std(double[] values, double knownMean) {
        if (values.length == 0) return 0.0;
        double sum = 0.0;
        for (double value : values) {
            double d = value - knownMean;
            sum += d * d;
        }
        return Math.sqrt(sum / values.length);
    }

    private static double percentile(double[] sorted, double p) {
        if (sorted.length == 0) return 0.0;
        int index = Math.min(sorted.length - 1, Math.max(0, (int) Math.floor(sorted.length * p)));
        return sorted[index];
    }

    private static double correlation(double[] a, double[] b) {
        int n = Math.min(a.length, b.length);
        if (n < 2) return 0.0;
        double ma = 0.0;
        double mb = 0.0;
        for (int i = 0; i < n; i++) {
            ma += a[i];
            mb += b[i];
        }
        ma /= n;
        mb /= n;
        double sa = 0.0;
        double sb = 0.0;
        double sab = 0.0;
        for (int i = 0; i < n; i++) {
            double da = a[i] - ma;
            double db = b[i] - mb;
            sa += da * da;
            sb += db * db;
            sab += da * db;
        }
        double denom = Math.sqrt(sa * sb);
        return denom > 1e-12 ? sab / denom : 0.0;
    }

    private static int channelFeatures(double[] values, double[] out, int offset) {
        int n = values.length;
        double[] abs = new double[n];
        double[] sortedAbs = new double[n];
        double sum = 0.0;
        double absSum = 0.0;
        for (int i = 0; i < n; i++) {
            double v = values[i];
            double a = Math.abs(v);
            abs[i] = a;
            sortedAbs[i] = a;
            sum += v;
            absSum += a;
        }
        Arrays.sort(sortedAbs);

        double m = n == 0 ? 0.0 : sum / n;
        double ma = n == 0 ? 0.0 : absSum / n;
        double variance = 0.0;
        for (int i = 0; i < n; i++) {
            double d = values[i] - m;
            variance += d * d;
        }
        double sd = n == 0 ? 0.0 : Math.sqrt(variance / n);
        double p10 = percentile(sortedAbs, 0.1);
        double p50 = percentile(sortedAbs, 0.5);
        double p90 = percentile(sortedAbs, 0.9);
        double max = sortedAbs.length == 0 ? 0.0 : sortedAbs[sortedAbs.length - 1];

        int zeros = 0;
        int small = 0;
        int large = 0;
        int signChanges = 0;
        double diffSum = 0.0;
        Set<Long> rounded = new HashSet<>();
        for (int i = 0; i < n; i++) {
            double a = abs[i];
            if (a < 1e-7) zeros++;
            if (a < 0.05) small++;
            if (a > 5) large++;
            rounded.add(Math.round(values[i] * 1e6));
            if (i > 0) {
                if (values[i] * values[i - 1] < 0) signChanges++;
                diffSum += Math.abs(values[i] - values[i - 1]);
            }
        }

        double ac = 0.0;
        if (n > 2) {
            double ma1 = 0.0;
            double ma2 = 0.0;
            for (int i = 0; i < n - 1; i++) {
                ma1 += abs[i];
                ma2 += abs[i + 1];
            }
            ma1 /= (n - 1);
            ma2 /= (n - 1);
            double sa = 0.0;
            double sb = 0.0;
            double sab = 0.0;
            for (int i = 0; i < n - 1; i++) {
                double da = abs[i] - ma1;
                double db = abs[i + 1] - ma2;
                sa += da * da;
                sb += db * db;
                sab += da * db;
            }
            double denom = Math.sqrt(sa * sb);
            ac = denom > 1e-12 ? sab / denom : 0.0;
        }

        int p = offset;
        out[p++] = m;
        out[p++] = sd;
        out[p++] = ma;
        out[p++] = p10;
        out[p++] = p50;
        out[p++] = p90;
        out[p++] = max;
        out[p++] = zeros / (double) n;
        out[p++] = small / (double) n;
        out[p++] = large / (double) n;
        out[p++] = rounded.size() / (double) n;
        out[p++] = signChanges / (double) Math.max(1, n - 1);
        out[p++] = diffSum / Math.max(1, n - 1) / (ma + 1e-6);
        out[p++] = ac;
        out[p++] = Math.log1p(ma);
        out[p++] = Math.log1p(p90);
        out[p++] = Math.log1p(max);
        out[p++] = Math.log1p(sd);
        return p;
    }

    private static double fitFraction(double[] values, int length, double grid, double tolerance) {
        if (length == 0 || !(grid > 0)) return 0.0;
        double inv = 1.0 / grid;
        int good = 0;
        for (int i = 0; i < length; i++) {
            double q = values[i] * inv;
            double residual = Math.abs(q - Math.floor(q + 0.5));
            if (residual <= tolerance) good++;
        }
        return good / (double) length;
    }

    private static int gridFeatures(double[] values, int length, double[] out, int offset) {
        int p = offset;
        if (length < 6) {
            for (int i = 0; i < GRID_FEATURES; i++) out[p++] = 0.0;
            return p;
        }

        double bestFit = 0.0;
        double bestGrid = 0.0;
        for (double grid : GRIDS) {
            double fit = fitFraction(values, length, grid, 0.02);
            if (fit > bestFit) {
                bestFit = fit;
                bestGrid = grid;
            }
        }

        out[p++] = bestFit;
        out[p++] = Math.log(bestGrid + 1e-9);
        for (double grid : FIXED_GRIDS) {
            out[p++] = fitFraction(values, length, grid, 0.02);
        }

        double[] sorted = Arrays.copyOf(values, length);
        Arrays.sort(sorted);
        double[] unique = new double[length];
        int uniqueCount = 0;
        for (int i = 0; i < length; i++) {
            if (uniqueCount == 0 || sorted[i] - unique[uniqueCount - 1] > 1e-6) {
                unique[uniqueCount++] = sorted[i];
            }
        }
        double minGap = Double.POSITIVE_INFINITY;
        for (int i = 1; i < uniqueCount; i++) {
            minGap = Math.min(minGap, unique[i] - unique[i - 1]);
        }
        double median = percentile(Arrays.copyOf(unique, uniqueCount), 0.5);
        out[p++] = Math.log((Double.isInfinite(minGap) ? 0.0 : minGap) / (median + 1e-9) + 1e-9);
        out[p++] = Math.log(uniqueCount / (double) length + 1e-9);
        return p;
    }
}
