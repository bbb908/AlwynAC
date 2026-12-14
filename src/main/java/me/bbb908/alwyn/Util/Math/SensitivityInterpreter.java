package me.bbb908.alwyn.Util.Math;

import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;
import me.bbb908.alwyn.Util.Data.PackerValues;

import java.util.List;

public class SensitivityInterpreter {

    public static int estimateSensitivity(List<Double> pitchDeltas) {
        double gcd = pitchDeltas.get(0);
        for (int i = 1; i < pitchDeltas.size(); i++) {
            gcd = getGCD(gcd, pitchDeltas.get(i));
        }

        double gcdFactor = gcd / (1.2 * 0.15);
        double f = Math.cbrt(gcdFactor);
        double sensitivity = (f - 0.2) / 0.6;

        sensitivity = (sensitivity*100)-20; // idk why 20, just is

        return (int) Math.abs(Math.round(sensitivity));
    }

    public static double getGCD(double a, double b) {
        while (Math.abs(b) > 0.0001) {
            double temp = b;
            b = a % b;
            a = temp;
        }
        return a;
    }

    // For a gcd check in future
    public static boolean isRotationValid(float deltaPitch, float calculatedGCD) {
        if (Math.abs(deltaPitch) < 0.005) return true;

        float remainder = Math.abs(deltaPitch) % calculatedGCD;
        float distanceToNearestStep = Math.min(remainder, calculatedGCD - remainder);

        return distanceToNearestStep < 1e-4;
    }
}
