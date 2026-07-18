package com.nstut.createstarbound.bridge;

import com.nstut.createstarbound.CreateStarbound;
import com.nstut.createstarbound.bridge.compat.CreateKineticsCompat;
import com.nstut.createstarbound.bridge.sable.StarboundSubLevelContainerAccess;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.util.SableNBTUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Transfers a Sable SubLevel (simulated contraption) from one dimension to another.
 *
 * The important rule is copy-before-delete: the source sublevel is only removed
 * after the destination sublevel has been allocated, loaded, and validated.
 */
public class ContraptionTransferService {

    private static final long TRANSFER_COOLDOWN_TICKS = 100;
    private static final Map<UUID, Long> COOLDOWN_UNTIL = new ConcurrentHashMap<>();

    public static boolean canTransfer(SubLevel subLevel, ServerLevel level) {
        Long until = COOLDOWN_UNTIL.get(subLevel.getUniqueId());
        if (until == null) return true;
        if (level.getGameTime() >= until) {
            COOLDOWN_UNTIL.remove(subLevel.getUniqueId(), until);
            return true;
        }
        return false;
    }

    public static void transferContraption(
            SubLevel subLevel,
            ServerLevel source,
            ResourceKey<Level> destKey,
            ServerLevel dest,
            TransitDestination destInfo
    ) {
        if (!(subLevel instanceof ServerSubLevel serverSubLevel)) return;

        ServerSubLevelContainer sourceContainer = SubLevelContainer.getContainer(source);
        ServerSubLevelContainer destContainer = SubLevelContainer.getContainer(dest);

        if (sourceContainer == null) {
            CreateStarbound.LOGGER.error("No source SubLevelContainer in {}", source.dimension().location());
            return;
        }

        if (destContainer == null) {
            CreateStarbound.LOGGER.error("No destination SubLevelContainer in {}", destKey.location());
            return;
        }

        Vector3d oldPos = new Vector3d(serverSubLevel.logicalPose().position());
        Vector3d angularVel = captureAngularVelocity(serverSubLevel);
        Vector3d linearVel = captureLinearVelocity(serverSubLevel);
        BoundingBox3dc sourceBounds = serverSubLevel.boundingBox();
        CreateStarbound.LOGGER.info(
                "Transferring contraption from {} to {} boundsY={}..{} linearVel={} angularVel={}",
                source.dimension().location(), destKey.location(),
                sourceBounds.minY(), sourceBounds.maxY(), linearVel, angularVel);
        SubLevelData serialized = SubLevelSerializer.toData(serverSubLevel, List.of());

        Vector3d destPos = new Vector3d(oldPos.x(), destInfo.y(), oldPos.z());
        Pose3d destPose = new Pose3d(destPos,
                new Quaterniond(serverSubLevel.logicalPose().orientation()),
                new Vector3d(serverSubLevel.logicalPose().rotationPoint()),
                new Vector3d(serverSubLevel.logicalPose().scale()));

        List<EntityTransfer> entities = collectEntitiesForTransfer(serverSubLevel);

        ServerSubLevel newSubLevel = null;
        try {
            newSubLevel = loadSerializedIntoFreePlot(
                    destContainer, serialized, serverSubLevel, destPose, linearVel, angularVel, source, dest);
        } catch (Exception e) {
            CreateStarbound.LOGGER.error("Destination load failed; leaving source contraption intact", e);
            return;
        }

        sourceContainer.removeSubLevel(serverSubLevel, SubLevelRemovalReason.REMOVED);
        COOLDOWN_UNTIL.remove(serverSubLevel.getUniqueId());
        COOLDOWN_UNTIL.put(newSubLevel.getUniqueId(), dest.getGameTime() + TRANSFER_COOLDOWN_TICKS);

        Map<UUID, Entity> transferredEntities = new HashMap<>();
        for (EntityTransfer transfer : entities) {
            Entity entity = transfer.entity();
            try {
                Vec3 newWorld = destPose.transformPosition(transfer.localPosition());
                Vec3 newVelocity = destPose.transformNormal(transfer.localVelocity());

                if (entity instanceof ServerPlayer player) {
                    player.teleportTo(dest, newWorld.x, newWorld.y, newWorld.z,
                            Set.of(), entity.getYRot(), entity.getXRot());
                } else {
                    entity.teleportTo(dest, newWorld.x, newWorld.y, newWorld.z,
                            Set.of(), entity.getYRot(), entity.getXRot());
                }
                entity.setDeltaMovement(newVelocity);
                transferredEntities.put(entity.getUUID(), entity);

                if (entity instanceof LivingEntity living) {
                    applyGravity(living, dest);
                }
            } catch (Exception e) {
                CreateStarbound.LOGGER.error("Entity transfer failed for {}", entity, e);
            }
        }
        restoreVehicleLinks(entities, transferredEntities);

        CreateStarbound.LOGGER.info("Transfer complete to {} as {}", destKey.location(), newSubLevel.getUniqueId());
    }

    private static List<EntityTransfer> collectEntitiesForTransfer(ServerSubLevel subLevel) {
        ServerLevel source = subLevel.getLevel();
        Pose3dc pose = subLevel.logicalPose();
        BoundingBox3dc bounds = subLevel.boundingBox();
        AABB searchBounds = new AABB(
                bounds.minX() - 4.0, bounds.minY() - 4.0, bounds.minZ() - 4.0,
                bounds.maxX() + 4.0, bounds.maxY() + 4.0, bounds.maxZ() + 4.0);

        List<EntityTransfer> transfers = new ArrayList<>();
        for (Entity entity : source.getEntities((Entity) null, searchBounds, e -> shouldTransferEntity(subLevel, e))) {
            transfers.add(new EntityTransfer(
                    entity,
                    pose.transformPositionInverse(entity.position()),
                    pose.transformNormalInverse(entity.getDeltaMovement()),
                    entity.getVehicle() == null ? null : entity.getVehicle().getUUID()
            ));
        }

        CreateStarbound.LOGGER.info(
                "Collected {} entities for contraption transfer {} in {}",
                transfers.size(), subLevel.getUniqueId(), source.dimension().location());
        return transfers;
    }

    private static boolean shouldTransferEntity(ServerSubLevel subLevel, Entity entity) {
        if (entity.isRemoved()) return false;
        if (Sable.HELPER.getTrackingOrVehicleSubLevel(entity) == subLevel) return true;
        return entity.getBoundingBox().intersects(toAabb(subLevel.boundingBox()).inflate(0.25));
    }

    private static AABB toAabb(BoundingBox3dc bounds) {
        return new AABB(bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ());
    }

    private static void restoreVehicleLinks(List<EntityTransfer> transfers, Map<UUID, Entity> transferredEntities) {
        for (EntityTransfer transfer : transfers) {
            if (transfer.vehicleId() == null) continue;

            Entity entity = transferredEntities.get(transfer.entity().getUUID());
            Entity vehicle = transferredEntities.get(transfer.vehicleId());
            if (entity != null && vehicle != null && entity.getVehicle() != vehicle) {
                entity.startRiding(vehicle, true);
            }
        }
    }

    private static Vector3d captureLinearVelocity(ServerSubLevel subLevel) {
        RigidBodyHandle handle = RigidBodyHandle.of(subLevel);
        return handle == null ? new Vector3d() : handle.getLinearVelocity(new Vector3d());
    }

    private static Vector3d captureAngularVelocity(ServerSubLevel subLevel) {
        RigidBodyHandle handle = RigidBodyHandle.of(subLevel);
        return handle == null ? new Vector3d() : handle.getAngularVelocity(new Vector3d());
    }

    private static ServerSubLevel loadSerializedIntoFreePlot(
            ServerSubLevelContainer container,
            SubLevelData data,
            ServerSubLevel sourceSubLevel,
            Pose3d destinationPose,
            Vector3dc linearVelocity,
            Vector3dc angularVelocity,
            ServerLevel source,
            ServerLevel destination
    ) {
        ServerSubLevel loaded = null;
        try {
            UUID destinationId = UUID.randomUUID();
            loaded = (ServerSubLevel) ((StarboundSubLevelContainerAccess) container)
                    .createstarbound$allocateNewSubLevel(destinationId, destinationPose);

            CompoundTag tag = data.fullTag().copy();
            tag.putUUID("uuid", destinationId);
            CompoundTag plotTag = tag.getCompound("plot");
            adaptPlotForDestination(plotTag, sourceSubLevel.getPlot(), loaded.getPlot(), source, destination, destinationPose);
            tag.put("pose", SableNBTUtils.writePose3d(destinationPose));
            BlockPos plotOffset = getPlotBlockOffset(sourceSubLevel.getPlot(), loaded.getPlot());
            CreateKineticsCompat.prepareTransferredKinetics(plotTag, plotOffset);
            ServerLevelPlot plot = loaded.getPlot();
            plot.load(tag.getCompound("plot"));
            CreateKineticsCompat.rebuildTransferredKinetics(loaded);

            if (plot.getBoundingBox() == BoundingBox3i.EMPTY || plot.getBoundingBox().volume() <= 0) {
                throw new IllegalStateException("Loaded destination plot has invalid bounds: " + plot.getBoundingBox());
            }

            loaded.logicalPose().set(destinationPose);
            container.physicsSystem().getPipeline().teleport(
                    loaded,
                    destinationPose.position(),
                    destinationPose.orientation()
            );
            loaded.updateLastPose();

            container.physicsSystem().getPipeline().resetVelocity(loaded);
            container.physicsSystem().getPipeline().addLinearAndAngularVelocity(loaded, linearVelocity, angularVelocity);

            if (tag.contains("display_name")) {
                loaded.setName(tag.getString("display_name"));
            }

            if (tag.contains("user_data")) {
                loaded.setUserDataTag(tag.getCompound("user_data").copy());
            }

            loaded.updateBoundingBox();
            loaded.forceUpdateGlobalBounds();
            return loaded;
        } catch (RuntimeException e) {
            if (loaded != null && !loaded.isRemoved()) {
                container.removeSubLevel(loaded, SubLevelRemovalReason.REMOVED);
            }
            throw e;
        }
    }

    private static BlockPos getPlotBlockOffset(ServerLevelPlot sourcePlot, ServerLevelPlot destinationPlot) {
        int blockOffsetX = (destinationPlot.getChunkMin().x - sourcePlot.getChunkMin().x) * 16;
        int blockOffsetZ = (destinationPlot.getChunkMin().z - sourcePlot.getChunkMin().z) * 16;
        return new BlockPos(blockOffsetX, 0, blockOffsetZ);
    }

    private static void adaptPlotForDestination(
            CompoundTag plotTag,
            ServerLevelPlot sourcePlot,
            ServerLevelPlot destinationPlot,
            ServerLevel source,
            ServerLevel destination,
            Pose3d destinationPose
    ) {
        int sectionIndexOffset = source.getMinSection() - destination.getMinSection();
        BlockPos plotOffset = getPlotBlockOffset(sourcePlot, destinationPlot);

        if (plotOffset.getX() != 0 || plotOffset.getZ() != 0) {
            destinationPose.rotationPoint().add(plotOffset.getX(), 0.0, plotOffset.getZ());
        }

        CompoundTag chunks = plotTag.getCompound("chunks");
        for (String chunkKey : new ArrayList<>(chunks.getAllKeys())) {
            CompoundTag chunk = chunks.getCompound(chunkKey);
            relocateVerticalSections(chunk, sectionIndexOffset, destination);
        }

        if (sectionIndexOffset != 0 || plotOffset.getX() != 0 || plotOffset.getZ() != 0) {
            CreateStarbound.LOGGER.info(
                    "Adapted transferred plot for destination offset blocks=({}, {}, {}) sections={}",
                    plotOffset.getX(), plotOffset.getY(), plotOffset.getZ(), sectionIndexOffset);
        }
    }

    private static void relocateVerticalSections(
            CompoundTag chunk,
            int sectionIndexOffset,
            ServerLevel destination
    ) {
        if (sectionIndexOffset == 0) return;

        CompoundTag sections = chunk.getCompound("sections");
        CompoundTag relocated = new CompoundTag();
        for (String sectionKey : sections.getAllKeys()) {
            int destinationIndex = Integer.parseInt(sectionKey) + sectionIndexOffset;
            if (destinationIndex >= 0 && destinationIndex < destination.getSectionsCount()) {
                relocated.put(Integer.toString(destinationIndex), sections.get(sectionKey).copy());
            } else {
                throw new IllegalStateException("Transferred section falls outside destination build height");
            }
        }
        chunk.put("sections", relocated);
    }

    private static void applyGravity(LivingEntity entity, ServerLevel dest) {
        try {
            Class<?> uc = Class.forName("com.st0x0ef.stellaris.common.utils.Utils");
            uc.getMethod("handleGravityChange", LivingEntity.class, Level.class).invoke(null, entity, dest);
        } catch (ClassNotFoundException ignored) {
            // Stellaris not installed
        } catch (Exception e) {
            CreateStarbound.LOGGER.warn("Gravity apply failed", e);
        }
    }

    private record EntityTransfer(Entity entity, Vec3 localPosition, Vec3 localVelocity, UUID vehicleId) {}
}
