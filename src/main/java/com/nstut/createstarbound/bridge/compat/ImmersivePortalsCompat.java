package com.nstut.createstarbound.bridge.compat;

import com.nstut.createstarbound.CreateStarbound;
import com.nstut.createstarbound.bridge.SpaceRouteRegistry;
import com.nstut.createstarbound.bridge.TransitDestination;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Soft dependency integration with Immersive Portals.
 * Uses reflection to avoid hard compile-time dependency issues.
 * Detects portal traversal and routes contraptions through IP portals.
 */
public class ImmersivePortalsCompat {

    private static boolean checked = false;
    private static boolean available = false;
    private static Class<?> portalClass;
    private static Object portalEntityType;
    private static Method getDestDimMethod;
    private static Method getDestPosMethod;
    private static Method getOriginPosMethod;
    private static Method transformPointMethod;
    private static Method setOriginPosMethod;
    private static Method setDestDimMethod;
    private static Method setDestinationMethod;
    private static Method setWidthMethod;
    private static Method setHeightMethod;
    private static Method setAxisWMethod;
    private static Method setAxisHMethod;
    private static Method reloadPortalMethod;

    public static boolean isAvailable() {
        if (!checked) {
            try {
                portalClass = Class.forName("qouteall.imm_ptl.core.portal.Portal");
                Field entityTypeField = portalClass.getField("ENTITY_TYPE");
                portalEntityType = entityTypeField.get(null);
                getDestDimMethod = portalClass.getMethod("getDestDim");
                getDestPosMethod = portalClass.getMethod("getDestPos");
                getOriginPosMethod = portalClass.getMethod("getOriginPos");
                transformPointMethod = portalClass.getMethod("transformPoint", Vec3.class);
                setOriginPosMethod = portalClass.getMethod("setOriginPos", Vec3.class);
                setDestDimMethod = portalClass.getMethod("setDestDim", ResourceKey.class);
                setDestinationMethod = portalClass.getMethod("setDestination", Vec3.class);
                setWidthMethod = portalClass.getMethod("setWidth", double.class);
                setHeightMethod = portalClass.getMethod("setHeight", double.class);
                setAxisWMethod = portalClass.getMethod("setAxisW", Vec3.class);
                setAxisHMethod = portalClass.getMethod("setAxisH", Vec3.class);
                reloadPortalMethod = portalClass.getMethod("reloadPortal");

                available = true;
                CreateStarbound.LOGGER.info("Immersive Portals compatibility enabled");
            } catch (ClassNotFoundException e) {
                available = false;
            } catch (NoSuchMethodException | NoSuchFieldException | IllegalAccessException e) {
                available = false;
                CreateStarbound.LOGGER.warn("Immersive Portals API mismatch: {}", e.getMessage());
            }
            checked = true;
        }
        return available;
    }

    /**
     * Reads the destination info from an IP portal entity.
     */
    public static TransitDestination readPortalDestination(Object portal) {
        if (!isAvailable()) return null;

        try {
            ResourceKey<Level> destDim = (ResourceKey<Level>) getDestDimMethod.invoke(portal);
            Vec3 destPos = (Vec3) getDestPosMethod.invoke(portal);

            if (destDim == null || destPos == null) return null;

            double gravity = 9.80665;
            boolean hasOxygen = true;

            if (SpaceRouteRegistry.isOrbit(destDim)) {
                gravity = 0.7;
                hasOxygen = false;
            } else if (SpaceRouteRegistry.isSurface(destDim)) {
                gravity = 9.80665;
                hasOxygen = true;
            }

            return new TransitDestination(destDim, gravity, hasOxygen, destPos.y);

        } catch (Exception e) {
            CreateStarbound.LOGGER.warn("Failed to read Immersive Portals destination", e);
            return null;
        }
    }

    /**
     * Creates a portal between two dimensions at the given positions.
     */
    public static void createPortal(
            ServerLevel fromLevel,
            ServerLevel toLevel,
            Vec3 fromPos,
            Vec3 toPos,
            double width,
            double height
    ) {
        if (!isAvailable()) return;

        try {
            Object portal = portalClass.getConstructor(EntityType.class, Level.class)
                    .newInstance(portalEntityType, fromLevel);

            setOriginPosMethod.invoke(portal, fromPos);
            setDestDimMethod.invoke(portal, toLevel.dimension());
            setDestinationMethod.invoke(portal, toPos);
            setWidthMethod.invoke(portal, width);
            setHeightMethod.invoke(portal, height);
            setAxisWMethod.invoke(portal, new Vec3(1, 0, 0));
            setAxisHMethod.invoke(portal, new Vec3(0, 1, 0));

            fromLevel.addFreshEntity((Entity) portal);
            reloadPortalMethod.invoke(portal);

            CreateStarbound.LOGGER.info("Created IP portal from {} to {}",
                    fromLevel.dimension().location(), toLevel.dimension().location());

        } catch (Exception e) {
            CreateStarbound.LOGGER.error("Failed to create Immersive Portals portal", e);
        }
    }
}
