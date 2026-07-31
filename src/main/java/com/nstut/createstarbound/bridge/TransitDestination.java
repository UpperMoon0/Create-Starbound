package com.nstut.createstarbound.bridge;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Destination dimension and placement height for a contraption transfer.
 */
public record TransitDestination(
        ResourceKey<Level> dimension,
        double y
) {}
