package com.nstut.createstarbound.bridge;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Maps planet surface dimensions to their orbit dimensions and vice versa.
 *
 * Routes are supplied by the active space-mod integration. There are deliberately
 * no built-in routes: attempting to guess a destination can send a contraption to
 * a dimension that is absent or has incompatible transition semantics.
 */
public class SpaceRouteRegistry {

    private static final Map<ResourceKey<Level>, ResourceKey<Level>> SURFACE_TO_ORBIT = new HashMap<>();
    private static final Map<ResourceKey<Level>, ResourceKey<Level>> ORBIT_TO_SURFACE = new HashMap<>();

    public static void register(ResourceKey<Level> orbit, ResourceKey<Level> surface) {
        ORBIT_TO_SURFACE.put(orbit, surface);
        SURFACE_TO_ORBIT.put(surface, orbit);
    }

    public static Optional<ResourceKey<Level>> getOrbit(ResourceKey<Level> surface) {
        return Optional.ofNullable(SURFACE_TO_ORBIT.get(surface));
    }

    public static Optional<ResourceKey<Level>> getSurface(ResourceKey<Level> orbit) {
        return Optional.ofNullable(ORBIT_TO_SURFACE.get(orbit));
    }

    public static boolean isOrbit(ResourceKey<Level> dimension) {
        return ORBIT_TO_SURFACE.containsKey(dimension);
    }

    public static boolean isSurface(ResourceKey<Level> dimension) {
        return SURFACE_TO_ORBIT.containsKey(dimension);
    }

    public static boolean isKnown(ResourceKey<Level> dimension) {
        return isOrbit(dimension) || isSurface(dimension);
    }

    public static Optional<ResourceKey<Level>> routeUpward(ResourceKey<Level> current) {
        return isSurface(current) ? getOrbit(current) : Optional.empty();
    }

    public static Optional<ResourceKey<Level>> routeDownward(ResourceKey<Level> current) {
        return isOrbit(current) ? getSurface(current) : Optional.empty();
    }
}
