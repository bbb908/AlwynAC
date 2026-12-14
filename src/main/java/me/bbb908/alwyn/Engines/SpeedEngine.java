package me.bbb908.alwyn.Engines;

import me.bbb908.alwyn.PlayerData.Profile;
import me.bbb908.alwyn.Alwyn;

public class SpeedEngine {

    public static double getExtraSpeed(Profile profile) {

        double extra = 0;

        if (profile.getMovementPacker().motionY > 0.4) {
            extra+=0.3;
        }

        if (profile.getPlayer().isFlying()) {
            extra+=10;
        }

        extra += profile.getVelocityCompensationAmount();

        return extra;

    }

}
