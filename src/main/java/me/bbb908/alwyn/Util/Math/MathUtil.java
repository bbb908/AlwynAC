package me.bbb908.alwyn.Util.Math;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

public class MathUtil {
    public static boolean isNegative(double a) {
        return Math.abs(a) == a;
    }

    public static class IQRInfo {
        public double q1;
        public double q3;
        public double IQR;

        public IQRInfo(double q1,double q3,double IQR) {
            this.q1 = q1;
            this.q3 = q3;
            this.IQR = IQR;
        }
    }

    public static double wrapYaw(double yaw) {
        return ((yaw + 180) % 360) -180;
    }

    public static IQRInfo calculateIQRInfo(List<Double> data) {
        Collections.sort(data);
        int n = data.size();
        if (n < 4) return null;

        int mid = n / 2;
        List<Double> lowerHalf = data.subList(0, mid);
        List<Double> upperHalf = (n % 2 == 0)
                ? data.subList(mid, n)
                : data.subList(mid + 1, n);

        double q1 = getMedian(lowerHalf);
        double q3 = getMedian(upperHalf);

        return new IQRInfo(q1,q3,q3-q1);
    }

    private static double getMedian(List<Double> list) {
        int n = list.size();
        if (n % 2 == 0) {
            return (list.get(n / 2 - 1) + list.get(n / 2)) / 2.0;
        } else {
            return list.get(n / 2);
        }
    }

    public static double getMean(List<Double> list) {
        double total = 0;

        for (double v : list) {
            total += v;
        }

        return total/list.size();
    }

    public static double std_pop(List<Double> list) {
        double avg = getMean(list);

        List<Double> subbed = new ArrayList<>();

        for (double v : list) {
            subbed.add(Math.pow(v-avg,2));
        }

        double total = 0;

        for (double v : subbed) {
            total += v;
        }

        return Math.sqrt(total);
    }

    public static double min(List<Double> list) {
        Double lowest = null;

        for (double v : list) {
            if (lowest == null || lowest > v) {
                lowest = v;
            }
        }

        if (lowest == null) return 0.0;

        return lowest;
    }

    public static float getSTD(List<Double> list, float mean) {
        double variance = getVariance(list, mean);
        return (float) Math.sqrt(variance/(list.size() - 1));
    }

    private static float getVariance(List<Double> list, float mean) {
        List<Double> deviation = getDeviationsFromMean(list, mean);
        float variance = 0;
        for (final double localDeviation : deviation) {
            variance += (float) Math.pow(localDeviation,2);
        }
        return variance;
    }

    private static List<Double> getDeviationsFromMean(List<Double> list, float mean) {
        List<Double> deviation = new ArrayList<>();

        for (int i = 0; i < list.size(); i++) {
            deviation.set(i, list.get(i) - mean);
        }

        return deviation;
    }

    public static float getZScore(float a, float mean, float std) {
        return (a - mean)/std;
    }

    public static float getPercentile(float val, float[] datapoints) {
        int lessOrEqual = 0;
        for (float i : datapoints) {
            if (i <= val) lessOrEqual++; else break;
        }
        return (float) Math.floor(((float) lessOrEqual/(float) datapoints.length) * 100f);
    }

    public static double max(List<Double> list) {
        Double highest = null;

        for (double v : list) {
            if (highest == null || highest < v) {
                highest = v;
            }
        }

        if (highest == null) return 0.0;

        return highest;
    }

    public static boolean isNearlySame(double d1, double d2, double number) {
        return Math.abs(d1 - d2) < number;
    }

    public static double getAverage(Collection<? extends Number> values) {
        double average = 0.0;

        for (Number number : values) {
            average += number.doubleValue();
        }

        return average / values.size();
    }

    public static double getStandardDeviation(Collection<? extends Number> values) {
        if (values.isEmpty()) {
            return 0.0;
        }

        double mean = getAverage(values);
        double variance = 0.0;

        for (Number number : values) {
            double diff = number.doubleValue() - mean;
            variance += diff * diff;
        }

        return Math.sqrt(variance / values.size());
    }
}
