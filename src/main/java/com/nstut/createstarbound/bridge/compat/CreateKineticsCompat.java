package com.nstut.createstarbound.bridge.compat;

import com.nstut.createstarbound.CreateStarbound;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Optional;

public final class CreateKineticsCompat {

    private CreateKineticsCompat() {
    }

    public static void prepareTransferredKinetics(CompoundTag plotTag, BlockPos plotOffset) {
        int prepared = 0;
        CompoundTag chunks = plotTag.getCompound("chunks");
        for (String chunkKey : chunks.getAllKeys()) {
            CompoundTag chunk = chunks.getCompound(chunkKey);
            ListTag blockEntities = chunk.getList("block_entities", Tag.TAG_COMPOUND);
            for (int i = 0; i < blockEntities.size(); i++) {
                CompoundTag blockEntity = blockEntities.getCompound(i);
                if (!isCreateKineticBlockEntity(blockEntity)) continue;

                translateBlockEntityPosition(blockEntity, plotOffset);
                translateKineticSource(blockEntity, plotOffset);
                blockEntity.remove("Network");
                blockEntity.putBoolean("NeedsSpeedUpdate", true);
                prepared++;
            }
        }

        if (prepared > 0) {
            CreateStarbound.LOGGER.info("Prepared {} transferred Create kinetic block entities", prepared);
        }
    }

    public static void rebuildTransferredKinetics(ServerSubLevel subLevel) {
        int kineticCount = 0;
        int generatedSources = 0;
        int passiveRelays = 0;

        for (PlotChunkHolder holder : subLevel.getPlot().getLoadedChunks()) {
            for (BlockEntity blockEntity : holder.getChunk().getBlockEntities().values()) {
                if (!(blockEntity instanceof KineticBlockEntity kinetic)) continue;

                kineticCount++;
                kinetic.network = null;
                kinetic.networkDirty = false;
                kinetic.updateSpeed = true;

                float generatedSpeed = kinetic.getGeneratedSpeed();
                if (generatedSpeed == 0.0f) {
                    if (!kinetic.hasSource()) {
                        kinetic.setSpeed(0.0f);
                        passiveRelays++;
                    }
                } else {
                    kinetic.source = null;
                    kinetic.setSpeed(generatedSpeed);
                    generatedSources++;
                }
                kinetic.setChanged();
            }
        }

        if (kineticCount > 0) {
            CreateStarbound.LOGGER.info(
                    "Rebuilt {} transferred Create kinetic block entities in {} (sources={}, relays={})",
                    kineticCount, subLevel.getLevel().dimension().location(), generatedSources, passiveRelays);
        }
    }

    private static boolean isCreateKineticBlockEntity(CompoundTag blockEntity) {
        String id = blockEntity.getString("id");
        return id.startsWith("create:") || id.startsWith("createtiers:");
    }

    private static void translateBlockEntityPosition(CompoundTag blockEntity, BlockPos offset) {
        if (offset.getX() != 0 && blockEntity.contains("x")) {
            blockEntity.putInt("x", blockEntity.getInt("x") + offset.getX());
        }
        if (offset.getZ() != 0 && blockEntity.contains("z")) {
            blockEntity.putInt("z", blockEntity.getInt("z") + offset.getZ());
        }
    }

    private static void translateKineticSource(CompoundTag blockEntity, BlockPos offset) {
        if (offset.getX() == 0 && offset.getZ() == 0) return;

        Optional<BlockPos> source = NbtUtils.readBlockPos(blockEntity, "Source");
        if (source.isEmpty()) return;

        BlockPos translated = source.get().offset(offset.getX(), 0, offset.getZ());
        blockEntity.put("Source", NbtUtils.writeBlockPos(translated));
    }
}
