package com.nstut.createstarbound.bridge;

import com.nstut.createstarbound.CreateStarbound;
import com.nstut.createstarbound.bridge.compat.StellarisCompat;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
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

    public static final double ASCEND_THRESHOLD = 512.0;
    public static final double DESCEND_THRESHOLD = -10.0;
    public static final double TRANSIT_Y_ALTITUDE = 600.0;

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

            double y = subLevel.logicalPose().position().y();
            TransitDestination dest = null;

            if (y >= ASCEND_THRESHOLD && SpaceRouteRegistry.isSurface(dimKey)) {
                ResourceKey<Level> orbitKey = SpaceRouteRegistry.getOrbit(dimKey).orElse(null);
                if (orbitKey != null) {
                    dest = resolveDestination(orbitKey);
                }
            } else if (y <= DESCEND_THRESHOLD && SpaceRouteRegistry.isOrbit(dimKey)) {
                ResourceKey<Level> surfaceKey = SpaceRouteRegistry.getSurface(dimKey).orElse(null);
                if (surfaceKey != null) {
                    dest = new TransitDestination(surfaceKey, 9.80665, true, TRANSIT_Y_ALTITUDE);
                }
            }

            if (dest != null) {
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
