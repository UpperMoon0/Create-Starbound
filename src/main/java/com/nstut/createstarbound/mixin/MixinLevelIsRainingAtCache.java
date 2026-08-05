package com.nstut.createstarbound.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Factorio-Style Per-Tick & Position Memoization for Level.isRainingAt.
 * Prevents redundant atmospheric/weather mixin recalculations (from atmosphere/sliceanddice)
 * on hundreds of entity ticks per server frame.
 */
@Mixin(value = Level.class, priority = 900)
public abstract class MixinLevelIsRainingAtCache {

    @Unique private long cs$rainCacheDayTime = -1L;
    @Unique private long cs$rainCachePosPacked = Long.MIN_VALUE;
    @Unique private boolean cs$rainCacheValue = false;

    @Inject(
        method = "isRainingAt(Lnet/minecraft/core/BlockPos;)Z",
        at = @At("HEAD"),
        cancellable = true
    )
    private void starbound$onIsRainingAtHead(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Level self = (Level) (Object) this;
        long currentDayTime = self.getLevelData() != null ? self.getLevelData().getDayTime() : 0L;
        long posPacked = pos != null ? pos.asLong() : 0L;

        if (this.cs$rainCacheDayTime == currentDayTime && this.cs$rainCachePosPacked == posPacked) {
            cir.setReturnValue(this.cs$rainCacheValue);
        }
    }

    @Inject(
        method = "isRainingAt(Lnet/minecraft/core/BlockPos;)Z",
        at = @At("RETURN")
    )
    private void starbound$onIsRainingAtReturn(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        Level self = (Level) (Object) this;
        this.cs$rainCacheDayTime = self.getLevelData() != null ? self.getLevelData().getDayTime() : 0L;
        this.cs$rainCachePosPacked = pos != null ? pos.asLong() : 0L;
        this.cs$rainCacheValue = cir.getReturnValueZ();
    }
}
