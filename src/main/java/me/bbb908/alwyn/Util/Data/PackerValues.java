package me.bbb908.alwyn.Util.Data;

import me.bbb908.alwyn.PlayerData.DataPackers.RotationPacker;

public class PackerValues {

    public float lastPitch,lastYaw,lastDeltaPitch,lastDeltaYaw,deltaYaw,deltaPitch;

    public PackerValues(RotationPacker packer) {
        this.lastPitch = packer.lastPitch;
        this.lastYaw = packer.lastYaw;
        this.lastDeltaPitch = packer.lastDeltaPitch;
        this.lastDeltaYaw = packer.lastDeltaYaw;
        this.deltaYaw = packer.deltaYaw;
        this.deltaPitch = packer.deltaPitch;
    }

}
