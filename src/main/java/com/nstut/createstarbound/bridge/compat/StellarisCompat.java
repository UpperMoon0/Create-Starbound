package com.nstut.createstarbound.bridge.compat;

import com.nstut.createstarbound.CreateStarbound;
import com.nstut.createstarbound.bridge.SpaceRouteRegistry;
import com.nstut.createstarbound.bridge.TransitDestination;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

/**
 * Soft dependency integration with Stellaris.
 * Uses reflection to avoid hard compile-time dependency on the Stellaris jar.
 * All methods are safe to call even when Stellaris is not installed.
 */
public class StellarisCompat {

    private static boolean checked = false;
    private static boolean available = false;
    private static Class<?> planetUtilClass;
    private static Class<?> stellarisDataClass;
    private static Class<?> planetClass;
    private static Method getPlanetMethod;
    private static Method getGravityMethod;
    private static Method getOrbitMethod;
    private static Method getMainPlanetMethod;
    private static Method getPlanetsMethod;
    private static Method getDimensionMethod;

    public static boolean isAvailable() {
        if (!checked) {
            try {
                planetUtilClass = Class.forName("com.st0x0ef.stellaris.common.utils.PlanetUtil");
                stellarisDataClass = Class.forName("com.st0x0ef.stellaris.common.data.planets.StellarisData");
                planetClass = Class.forName("com.st0x0ef.stellaris.common.data.planets.Planet");
                getPlanetMethod = planetUtilClass.getMethod("getPlanet", ResourceLocation.class);
                getGravityMethod = planetClass.getMethod("gravity");
                getOrbitMethod = planetClass.getMethod("orbit");
                getMainPlanetMethod = planetClass.getMethod("mainPlanet");
                getPlanetsMethod = stellarisDataClass.getMethod("getPlanets");
                getDimensionMethod = planetClass.getMethod("dimension");
                available = true;
                CreateStarbound.LOGGER.info("Stellaris compatibility enabled");
            } catch (ClassNotFoundException e) {
                available = false;
            } catch (NoSuchMethodException e) {
                available = false;
                CreateStarbound.LOGGER.warn("Stellaris API mismatch: {}", e.getMessage());
            }
            checked = true;
        }
        return available;
    }

    public static TransitDestination getTransitDestination(ResourceKey<Level> dimension) {
        if (!isAvailable()) return null;

        try {
            Object planet = getPlanetMethod.invoke(null, dimension.location());
            if (planet == null) return null;

            float gravity = (float) getGravityMethod.invoke(planet);
            Optional<?> orbit = (Optional<?>) getOrbitMethod.invoke(planet);
            Optional<?> mainPlanet = (Optional<?>) getMainPlanetMethod.invoke(planet);

            boolean hasOxygen = "minecraft".equals(dimension.location().getNamespace())
                    && "overworld".equals(dimension.location().getPath());

            return new TransitDestination(dimension, gravity, hasOxygen, 128.0);

        } catch (Exception e) {
            CreateStarbound.LOGGER.warn("Failed to query Stellaris planet data", e);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static void registerAllRoutes() {
        if (!isAvailable()) return;

        try {
            List<Object> planets = (List<Object>) getPlanetsMethod.invoke(null);

            for (Object planet : planets) {
                ResourceLocation dimId = (ResourceLocation) getDimensionMethod.invoke(planet);
                Optional<ResourceLocation> orbitOpt = (Optional<ResourceLocation>) getOrbitMethod.invoke(planet);
                Optional<ResourceLocation> mainPlanetOpt = (Optional<ResourceLocation>) getMainPlanetMethod.invoke(planet);

                ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, dimId);

                if (orbitOpt.isPresent()) {
                    ResourceKey<Level> orbitKey = ResourceKey.create(Registries.DIMENSION, orbitOpt.get());
                    SpaceRouteRegistry.register(orbitKey, dimKey);
                } else if (mainPlanetOpt.isPresent()) {
                    ResourceKey<Level> surfaceKey = ResourceKey.create(Registries.DIMENSION, mainPlanetOpt.get());
                    SpaceRouteRegistry.register(dimKey, surfaceKey);
                }
            }

            CreateStarbound.LOGGER.info("Registered {} Stellaris planet routes", planets.size());
        } catch (Exception e) {
            CreateStarbound.LOGGER.warn("Failed to register Stellaris planet routes", e);
        }
    }
}
