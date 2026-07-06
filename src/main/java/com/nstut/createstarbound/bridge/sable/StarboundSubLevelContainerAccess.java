package com.nstut.createstarbound.bridge.sable;

import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.SubLevel;

import java.util.UUID;

/**
 * Interface implemented onto Sable's SubLevelContainer by Create: Starbound's mixin.
 *
 * This keeps the UUID-preserving allocation helper in Starbound without modifying Sable.
 */
public interface StarboundSubLevelContainerAccess {
    SubLevel createstarbound$allocateNewSubLevel(UUID uuid, Pose3d pose);
}
