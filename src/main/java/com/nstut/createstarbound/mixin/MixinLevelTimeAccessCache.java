package com.nstut.createstarbound.mixin;

import com.nstut.createstarbound.util.TimeOfDayCacheEntry;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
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

    @Unique
    private static final ThreadLocal<TimeOfDayCacheEntry> starbound$timeOfDayCache = ThreadLocal.withInitial(TimeOfDayCacheEntry::new);

    @Inject(
        method = "getTimeOfDay(F)F",
        at = @At("HEAD"),
        cancellable = true
    )
    private void starbound$onGetTimeOfDayHead(float partialTick, CallbackInfoReturnable<Float> cir) {
        Level self = (Level) (Object) this;
        TimeOfDayCacheEntry entry = starbound$timeOfDayCache.get();
        long currentDayTime = self.getLevelData() != null ? self.getLevelData().getDayTime() : 0L;

        if (entry.isValid(self, currentDayTime, partialTick)) {
            cir.setReturnValue(entry.cachedValue);
        }
    }

    @Inject(
        method = "getTimeOfDay(F)F",
        at = @At("RETURN")
    )
    private void starbound$onGetTimeOfDayReturn(float partialTick, CallbackInfoReturnable<Float> cir) {
        Level self = (Level) (Object) this;
        TimeOfDayCacheEntry entry = starbound$timeOfDayCache.get();
        long currentDayTime = self.getLevelData() != null ? self.getLevelData().getDayTime() : 0L;
        entry.update(self, currentDayTime, partialTick, cir.getReturnValueF());
    }
}
