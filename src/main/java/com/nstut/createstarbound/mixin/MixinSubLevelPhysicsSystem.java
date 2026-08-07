package com.nstut.createstarbound.mixin;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.physics.config.PhysicsConfigData;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelPhysicsSystem.class, remap = false)
public class MixinSubLevelPhysicsSystem {

    @Shadow
    @Final
    private PhysicsConfigData config;

    @Inject(method = "tickPipelinePhysics", at = @At("HEAD"))
    private void onTickPipelinePhysics(ServerSubLevelContainer container, CallbackInfo ci) {
        boolean isSlow = true;
        for (ServerSubLevel subLevel : container.getAllSubLevels()) {
            if (subLevel.isRemoved()) continue;
            double lin = subLevel.latestLinearVelocity.lengthSquared();
            double ang = subLevel.latestAngularVelocity.lengthSquared();
            
            // If any sublevel is moving faster than ~0.1 m/s (squared = 0.01) or rotating quickly
            if (lin > 0.01 || ang > 0.01) {
                isSlow = false;
                break;
            }
        }

        if (isSlow) {
            // Adaptive substepping: reduce physics iterations when things are mostly stationary
            this.config.substepsPerTick = 1;
        } else {
            // Restore to the original configured value (default 2)
            this.config.substepsPerTick = 2;
        }
    }
}
