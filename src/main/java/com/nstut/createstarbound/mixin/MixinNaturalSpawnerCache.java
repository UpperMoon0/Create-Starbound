package com.nstut.createstarbound.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Factorio-Style Per-Tick Memoization Cache for NaturalSpawner.mobsAt.
 * Cuts mob spawner chunk tick overhead by memoizing spawn eligibility per tick.
 */
@Mixin(value = NaturalSpawner.class, priority = 900)
public abstract class MixinNaturalSpawnerCache {

    @Unique private static long starbound$mobsAtDayTime = -1L;
    @Unique private static long starbound$mobsAtPosPacked = Long.MIN_VALUE;
    @Unique private static MobCategory starbound$mobsAtCategory = null;
    @Unique private static WeightedRandomList<MobSpawnSettings.SpawnerData> starbound$mobsAtCachedResult = null;

    @Inject(
        method = "mobsAt",
        at = @At("HEAD"),
        cancellable = true
    )
    private static void starbound$onMobsAtHead(
            ServerLevel level,
            StructureManager structureManager,
            ChunkGenerator generator,
            MobCategory category,
            BlockPos pos,
            Holder<Biome> biome,
            CallbackInfoReturnable<WeightedRandomList<MobSpawnSettings.SpawnerData>> cir
    ) {
        long currentDayTime = level.getLevelData() != null ? level.getLevelData().getDayTime() : 0L;
        long posPacked = pos != null ? pos.asLong() : 0L;

        if (starbound$mobsAtDayTime == currentDayTime
                && starbound$mobsAtPosPacked == posPacked
                && starbound$mobsAtCategory == category
                && starbound$mobsAtCachedResult != null) {
            cir.setReturnValue(starbound$mobsAtCachedResult);
        }
    }

    @Inject(
        method = "mobsAt",
        at = @At("RETURN")
    )
    private static void starbound$onMobsAtReturn(
            ServerLevel level,
            StructureManager structureManager,
            ChunkGenerator generator,
            MobCategory category,
            BlockPos pos,
            Holder<Biome> biome,
            CallbackInfoReturnable<WeightedRandomList<MobSpawnSettings.SpawnerData>> cir
    ) {
        long currentDayTime = level.getLevelData() != null ? level.getLevelData().getDayTime() : 0L;
        starbound$mobsAtDayTime = currentDayTime;
        starbound$mobsAtPosPacked = pos != null ? pos.asLong() : 0L;
        starbound$mobsAtCategory = category;
        starbound$mobsAtCachedResult = cir.getReturnValue();
    }
}
