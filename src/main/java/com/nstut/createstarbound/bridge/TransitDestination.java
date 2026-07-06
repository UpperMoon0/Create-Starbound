package com.nstut.createstarbound.bridge;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Environment data for a destination dimension during a contraption transfer.
 * Used to adjust physics and apply the correct gravity/environment post-transfer.
 */
public record TransitDestination(
        ResourceKey<Level> dimension,
        double gravityMPS2,
        boolean hasOxygen,
        double y
) {
    public static final TransitDestination DEFAULT_OVERWORLD = new TransitDestination(
            Level.OVERWORLD, 9.80665, true, 600.0);

    public static final TransitDestination DEFAULT_EARTH_ORBIT = new TransitDestination(
            SpaceRouteRegistry.EARTH_ORBIT, 0.7, false, 128.0);
}
