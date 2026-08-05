package com.nstut.createstarbound.mixin;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Factorio-Style Per-Tick Memoization Cache for Level.getTimeOfDay.
 * Uses primitive instance fields directly on Level for zero classloader dependencies.
 */
@Mixin(value = Level.class, priority = 900)
public abstract class MixinLevelTimeAccessCache {

    @Unique private long cs$cachedDayTime = -1L;
    @Unique private float cs$cachedPartialTick = -1.0F;
    @Unique private float cs$cachedTimeOfDayValue = 0.0F;

    @Inject(
        method = "getTimeOfDay(F)F",
        at = @At("HEAD"),
        cancellable = true
    )
    private void starbound$onGetTimeOfDayHead(float partialTick, CallbackInfoReturnable<Float> cir) {
        Level self = (Level) (Object) this;
        long currentDayTime = self.getLevelData() != null ? self.getLevelData().getDayTime() : 0L;

        if (this.cs$cachedDayTime == currentDayTime && Float.compare(this.cs$cachedPartialTick, partialTick) == 0) {
            cir.setReturnValue(this.cs$cachedTimeOfDayValue);
        }
    }

    @Inject(
        method = "getTimeOfDay(F)F",
        at = @At("RETURN")
    )
    private void starbound$onGetTimeOfDayReturn(float partialTick, CallbackInfoReturnable<Float> cir) {
        Level self = (Level) (Object) this;
        this.cs$cachedDayTime = self.getLevelData() != null ? self.getLevelData().getDayTime() : 0L;
        this.cs$cachedPartialTick = partialTick;
        this.cs$cachedTimeOfDayValue = cir.getReturnValueF();
    }
}
