package com.nstut.createstarbound.bridge;

import com.nstut.createstarbound.CreateStarbound;
import com.nstut.createstarbound.Config;
import com.nstut.createstarbound.bridge.compat.StellarisCompat;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Detects when a simulated contraption should transit between dimensions.
 */
@EventBusSubscriber(modid = CreateStarbound.MODID)
public class ContraptionTransitDetector {

    public static final double DESCEND_THRESHOLD = 0.0;

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) return;
        if (serverLevel.getGameTime() % 10 != 0) return;

        ResourceKey<Level> dimKey = serverLevel.dimension();
        if (!SpaceRouteRegistry.isKnown(dimKey)) return;

        SubLevelContainer container = SubLevelContainer.getContainer(serverLevel);
        if (container == null) return;

        List<TransferCandidate> candidates = new ArrayList<>();

        for (SubLevel subLevel : container.getAllSubLevels()) {
            if (subLevel == null || subLevel.isRemoved()) continue;
            if (!ContraptionTransferService.canTransfer(subLevel, serverLevel)) continue;

            double y = subLevel.logicalPose().position().y();
            BoundingBox3dc bounds = subLevel.boundingBox();
            double boundaryY = Config.ASCEND_THRESHOLD.getAsDouble();
            TransitDestination dest = null;

            if (bounds.minY() >= boundaryY && SpaceRouteRegistry.isSurface(dimKey)) {
                ResourceKey<Level> orbitKey = SpaceRouteRegistry.getOrbit(dimKey).orElse(null);
                if (orbitKey != null) {
                    TransitDestination orbit = resolveDestination(orbitKey);
                    double relativeMinY = bounds.minY() - y;
                    double orbitY = DESCEND_THRESHOLD + Config.TRANSITION_OFFSET.getAsDouble() - relativeMinY;
                    dest = new TransitDestination(
                            orbit.dimension(), orbit.gravityMPS2(), orbit.hasOxygen(), orbitY);
                }
            } else if (bounds.maxY() <= DESCEND_THRESHOLD && SpaceRouteRegistry.isOrbit(dimKey)) {
                ResourceKey<Level> surfaceKey = SpaceRouteRegistry.getSurface(dimKey).orElse(null);
                if (surfaceKey != null) {
                    double relativeMaxY = bounds.maxY() - y;
                    double reentryY = boundaryY - Config.TRANSITION_OFFSET.getAsDouble() - relativeMaxY;
                    dest = new TransitDestination(surfaceKey, 9.80665, true, reentryY);
                }
            }

            if (dest != null) {
                CreateStarbound.LOGGER.info(
                        "Queueing contraption transit {} -> {} centerY={} boundsY={}..{} destY={}",
                        dimKey.location(), dest.dimension().location(), y, bounds.minY(), bounds.maxY(), dest.y());
                candidates.add(new TransferCandidate(subLevel, dest));
            }
        }

        for (TransferCandidate c : candidates) {
            ServerLevel destLevel = serverLevel.getServer().getLevel(c.dest.dimension());
            if (destLevel != null) {
                ContraptionTransferService.transferContraption(
                        c.subLevel, serverLevel, c.dest.dimension(), destLevel, c.dest);
            }
        }
    }

    private static TransitDestination resolveDestination(ResourceKey<Level> dim) {
        TransitDestination sd = StellarisCompat.getTransitDestination(dim);
        if (sd != null) return sd;
        return new TransitDestination(dim, 0.7, false, 128.0);
    }

    private record TransferCandidate(SubLevel subLevel, TransitDestination dest) {}
}
