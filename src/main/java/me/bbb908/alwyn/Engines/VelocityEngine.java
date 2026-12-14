package me.bbb908.alwyn.Engines;

import me.bbb908.alwyn.PlayerData.Profile;

public class VelocityEngine {

    public static VelocityCompensation calculateExtraForVelocity(Profile profile) {

        double veloLastSent = System.currentTimeMillis() - profile.velocityPacketSentTime;
        double veloDuration = (profile.appliedVelocity.x + profile.appliedVelocity.y + profile.appliedVelocity.z) * 50;

        VelocityCompensation veloCompensation = new VelocityCompensation(
                profile.velocityPacketSentTime,
                veloDuration,
                (profile.appliedVelocity.x + profile.appliedVelocity.y + profile.appliedVelocity.z) * 1.6
        );

        if (veloLastSent > veloCompensation.duration) {

            return null;

        } else {
            return veloCompensation;
        }

    }

    public static class VelocityCompensation {

        public double sentAt, duration, compAmount;

        public VelocityCompensation(double sentAt,double duration, double compAmount) {
            this.sentAt = sentAt;
            this.duration = Math.abs(duration);
            this.compAmount = Math.abs(compAmount);
        }

        @Override
        public String toString() {
            return duration+" "+compAmount;
        }

    }

}
