package com.nstut.createstarbound.bridge;

import com.nstut.createstarbound.CreateStarbound;
import com.nstut.createstarbound.bridge.sable.StarboundSubLevelContainerAccess;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

import java.util.*;

/**
 * Transfers a Sable SubLevel (simulated contraption) from one dimension to another.
 *
 * The important rule is copy-before-delete: the source sublevel is only removed
 * after the destination sublevel has been allocated, loaded, and validated.
 */
public class ContraptionTransferService {

    public static void transferContraption(
            SubLevel subLevel,
            ServerLevel source,
            ResourceKey<Level> destKey,
            ServerLevel dest,
            TransitDestination destInfo
    ) {
        if (!(subLevel instanceof ServerSubLevel serverSubLevel)) return;

        CreateStarbound.LOGGER.info("Transferring contraption from {} to {}",
                source.dimension().location(), destKey.location());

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
        SubLevelData serialized = SubLevelSerializer.toData(serverSubLevel, List.of());

        Vector3d destPos = new Vector3d(oldPos.x(), destInfo.y(), oldPos.z());
        Pose3d destPose = new Pose3d(destPos,
                new Quaterniond(serverSubLevel.logicalPose().orientation()),
                new Vector3d(serverSubLevel.logicalPose().rotationPoint()),
                new Vector3d(serverSubLevel.logicalPose().scale()));

        // Collect nearby entities before removing the source. Entity-to-sublevel
        // ownership is still a coarse heuristic here; the block/physics transfer is atomic.
        List<Entity> entities = source.getEntities((Entity) null,
                new AABB(oldPos.x() - 50, oldPos.y() - 50, oldPos.z() - 50,
                        oldPos.x() + 50, oldPos.y() + 50, oldPos.z() + 50),
                e -> subLevel.getPlot() != null
                        && subLevel.getPlot().contains(e.position()));

        ServerSubLevel newSubLevel = null;
        try {
            newSubLevel = loadSerializedIntoFreePlot(destContainer, serialized, destPose, linearVel, angularVel);
        } catch (Exception e) {
            CreateStarbound.LOGGER.error("Destination load failed; leaving source contraption intact", e);
            return;
        }

        sourceContainer.removeSubLevel(serverSubLevel, SubLevelRemovalReason.REMOVED);

        // Transfer entities
        for (Entity entity : entities) {
            try {
                Vec3 local = entity.position().subtract(oldPos.x(), oldPos.y(), oldPos.z());
                Vec3 newWorld = new Vec3(destPos.x() + local.x, destPos.y() + local.y, destPos.z() + local.z);

                if (entity instanceof ServerPlayer player) {
                    player.teleportTo(dest, newWorld.x, newWorld.y, newWorld.z,
                            Set.of(), entity.getYRot(), entity.getXRot());
                } else {
                    entity.teleportTo(dest, newWorld.x, newWorld.y, newWorld.z,
                            Set.of(), entity.getYRot(), entity.getXRot());
                }

                if (entity instanceof LivingEntity living) {
                    applyGravity(living, dest);
                }
            } catch (Exception e) {
                CreateStarbound.LOGGER.error("Entity transfer failed for {}", entity, e);
            }
        }

        CreateStarbound.LOGGER.info("Transfer complete to {} as {}", destKey.location(), newSubLevel.getUniqueId());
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
            Pose3d destinationPose,
            Vector3dc linearVelocity,
            Vector3dc angularVelocity
    ) {
        ServerSubLevel loaded = null;
        try {
            loaded = (ServerSubLevel) ((StarboundSubLevelContainerAccess) container)
                    .createstarbound$allocateNewSubLevel(data.uuid(), destinationPose);

            CompoundTag tag = data.fullTag();
            ServerLevelPlot plot = loaded.getPlot();
            plot.load(tag.getCompound("plot"));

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
}
