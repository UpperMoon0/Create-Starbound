package com.nstut.createstarbound.mixin;

import com.nstut.createstarbound.bridge.sable.StarboundSubLevelContainerAccess;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.SubLevel;
import org.joml.Vector2i;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.UUID;

/**
 * Adds a UUID-preserving allocation hook to Sable's SubLevelContainer.
 *
 * remap=false because Sable is a mod class with no SRG mapping.
 */
@Mixin(value = SubLevelContainer.class, remap = false)
public abstract class SubLevelContainerMixin implements StarboundSubLevelContainerAccess {

    @Invoker("getFirstEmptyPlot")
    protected abstract Vector2i createstarbound$getFirstEmptyPlot();

    @Override
    @Unique
    public SubLevel createstarbound$allocateNewSubLevel(UUID uuid, Pose3d pose) {
        Vector2i firstEmptyPlot = this.createstarbound$getFirstEmptyPlot();
        if (firstEmptyPlot == null) {
            throw new IllegalStateException("No empty plots left in the plotgrid");
        }
        return ((SubLevelContainer) (Object) this).allocateSubLevel(uuid, firstEmptyPlot.x, firstEmptyPlot.y, pose);
    }
}
