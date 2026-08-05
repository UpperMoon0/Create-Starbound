package com.nstut.createstarbound.mixin;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Short-circuits Sable's ServerSubLevelContainer.tick() when a dimension
 * has 0 loaded sub-levels/ships, saving 50%+ CPU tick budget on empty dimensions.
 */
@Mixin(value = ServerSubLevelContainer.class, remap = false)
public abstract class MixinServerSubLevelContainerEmptyTickOpt {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void starbound$onTickHead(CallbackInfo ci) {
        ServerSubLevelContainer self = (ServerSubLevelContainer) (Object) this;
        if (self.getLoadedCount() == 0 && self.getAllSubLevels().isEmpty()) {
            ci.cancel();
        }
    }
}
