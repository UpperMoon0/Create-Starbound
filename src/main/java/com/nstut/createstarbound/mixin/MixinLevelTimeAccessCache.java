package com.nstut.createstarbound.mixin;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Factorio-Style Per-Tick Memoization Cache for Level.getTimeOfDay.
 *
 * Prevents redundant orbital celestial calculations (e.g. Cosmonautics / Orekit matrix transforms)
 * from executing hundreds of times per server tick.
 * Owned by Create: Starbound mod.
 */
@Mixin(value = Level.class, priority = 900)
public abstract class MixinLevelTimeAccessCache {

    @Shadow public abstract long getDayTime();

    @Unique
    private static final ThreadLocal<CacheEntry> starbound$timeOfDayCache = ThreadLocal.withInitial(CacheEntry::new);

    @Inject(
        method = "getTimeOfDay(F)F",
        at = @At("HEAD"),
        cancellable = true
    )
    private void starbound$onGetTimeOfDayHead(float partialTick, CallbackInfoReturnable<Float> cir) {
        CacheEntry entry = starbound$timeOfDayCache.get();
        long currentDayTime = this.getDayTime();

        if (entry.isValid(this, currentDayTime, partialTick)) {
            cir.setReturnValue(entry.cachedValue);
        }
    }

    @Inject(
        method = "getTimeOfDay(F)F",
        at = @At("RETURN")
    )
    private void starbound$onGetTimeOfDayReturn(float partialTick, CallbackInfoReturnable<Float> cir) {
        CacheEntry entry = starbound$timeOfDayCache.get();
        entry.update(this, this.getDayTime(), partialTick, cir.getReturnValueF());
    }

    @Unique
    private static class CacheEntry {
        Object levelRef;
        long dayTime = -1;
        float partialTick = -1;
        float cachedValue;

        boolean isValid(Object level, long currentDayTime, float currentPartialTick) {
            return this.levelRef == level
                && this.dayTime == currentDayTime
                && Float.compare(this.partialTick, currentPartialTick) == 0;
        }

        void update(Object level, long currentDayTime, float currentPartialTick, float value) {
            this.levelRef = level;
            this.dayTime = currentDayTime;
            this.partialTick = currentPartialTick;
            this.cachedValue = value;
        }
    }
}
