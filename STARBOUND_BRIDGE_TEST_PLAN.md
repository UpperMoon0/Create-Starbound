# Create: Starbound Bridge Test Plan

This document tracks what has been implemented so far, how to test it in-game, what risks remain, and what should be built next.

## Current goal

Create: Starbound is the bridge mod between:

- Sable / Create Aeronautics simulated contraptions
- Stellaris planet and orbit dimensions
- Immersive Portals dimension continuity / visual portal infrastructure

The near-term goal is not yet a perfect seamless half-in/half-out ship transition. The current milestone is safer and smaller:

> When a Sable simulated contraption crosses an altitude boundary, move the whole sublevel from one dimension to another while preserving its UUID, blocks, pose, basic physics state, user data, and nearby entities as much as possible.

## What is implemented so far

### 1. Starbound-owned Sable bridge

Sable source is not modified. Create: Starbound uses a mixin to add a bridge interface to Sable's `SubLevelContainer`.

Files:

- `src/main/java/com/nstut/createstarbound/bridge/sable/StarboundSubLevelContainerAccess.java`
- `src/main/java/com/nstut/createstarbound/mixin/SubLevelContainerMixin.java`
- `src/main/resources/createstarbound.mixins.json`

Implemented behavior:

- Adds `createstarbound$allocateNewSubLevel(UUID, Pose3d)` onto Sable's `SubLevelContainer`.
- Uses a mixin `@Invoker` to call Sable's private `getFirstEmptyPlot()`.
- Calls Sable's existing public `allocateSubLevel(UUID, x, z, pose)`.
- Does not overwrite Sable's normal `allocateNewSubLevel(Pose3d)` anymore.

Why this matters:

- We do not own Sable, so Starbound should adapt to it instead of changing Sable internals.
- The previous implementation tried to reflect a method that did not exist at runtime. This is now fixed.

### 2. Safe copy-before-delete contraption transfer

File:

- `src/main/java/com/nstut/createstarbound/bridge/ContraptionTransferService.java`

Implemented behavior:

- Accepts a Sable `SubLevel`, source `ServerLevel`, destination dimension, destination `ServerLevel`, and `TransitDestination`.
- Serializes the source `ServerSubLevel` using Sable's `SubLevelSerializer.toData(...)`.
- Captures linear and angular velocity using Sable's `RigidBodyHandle`.
- Allocates a new destination sublevel through the Starbound mixin bridge.
- Loads the serialized plot data into the destination sublevel.
- Validates the destination plot bounds.
- Teleports the destination physics body to the destination pose.
- Restores velocity, display name, user data, bounding box, and global bounds.
- Removes the source sublevel only after destination loading succeeds.

Important safety fix:

- If destination loading fails, the source contraption is left intact.
- This avoids the old dangerous behavior where the source was removed before the destination was proven valid.

### 3. Automatic altitude-based transit detector

File:

- `src/main/java/com/nstut/createstarbound/bridge/ContraptionTransitDetector.java`

Implemented behavior:

- Runs every 10 server ticks.
- Checks Sable sublevels in known route dimensions.
- If a surface contraption reaches `Y >= 512`, it routes upward to orbit.
- If an orbit contraption reaches `Y <= -10`, it routes downward to the surface.
- Default transfer target heights:
  - Surface to orbit: destination Y `128`
  - Orbit to surface: destination Y `600`

Current hardcoded default route:

- `minecraft:overworld` ↔ `stellaris:earth_orbit`

### 4. Stellaris soft compatibility

File:

- `src/main/java/com/nstut/createstarbound/bridge/compat/StellarisCompat.java`

Implemented behavior:

- Uses reflection so Create: Starbound can still load if Stellaris is not present.
- Reads Stellaris planet data from `com.st0x0ef.stellaris.common.data.planets.StellarisData.getPlanets()`.
- Registers routes from planet surface dimensions to orbit dimensions.
- Queries gravity from Stellaris `Planet.gravity()`.

Registered during common setup:

- `src/main/java/com/nstut/createstarbound/CreateStarbound.java`

### 5. Immersive Portals soft compatibility scaffold

File:

- `src/main/java/com/nstut/createstarbound/bridge/compat/ImmersivePortalsCompat.java`

Implemented behavior:

- Reflectively detects Immersive Portals.
- Reads portal destination dimension and destination position.
- Has a helper for creating a basic Immersive Portals portal.

Important note:

- The current automatic transfer path does not yet use Immersive Portals for collision-based crossing.
- Immersive Portals is currently a compatibility scaffold, not the main movement mechanism.

### 6. Built and installed jar

Build command used:

```powershell
.\gradlew.bat build --no-daemon --stacktrace
```

Build result:

- `build/libs/createstarbound-1.0.0.jar`

Installed into the modpack:

- `../Inventors/mods/createstarbound-1.0.0.jar`

## How to test in-game

### Before launching

Make sure these jars are in the modpack's `mods` folder:

- `createstarbound-1.0.0.jar`
- `sable-neoforge-1.21.1-2.0.3.jar`
- `create-1.21.1-6.0.10.jar`
- `create-aeronautics-bundled-1.21.1-1.3.0.jar`
- `immersive_portals-6.0.7-all.jar`
- Stellaris, if you want real Stellaris orbit routes

Current installed Starbound jar:

```text
D:\Workspaces\Minecraft Projects\MC Mods\Inventors\Inventors\mods\createstarbound-1.0.0.jar
```

### Test 1: game boot smoke test

1. Launch the Inventors modpack.
2. Confirm Minecraft reaches the main menu.
3. Create or open a disposable test world.
4. Watch the latest log for:
   - Create: Starbound loading
   - Sable loading
   - no mixin crash from `createstarbound.mixins.json`
   - no `Stellaris API mismatch` warning if Stellaris is installed and expected

Expected result:

- The game boots.
- The world opens.
- No crash during mod construction or mixin application.

If it crashes:

- Save the full crash report and latest log.
- The most useful section will be the first `Caused by:` after any Mixin or classloading error.

### Test 2: verify route registration

In a world with Stellaris installed:

1. Open the latest log after world load.
2. Search for:

```text
Stellaris compatibility enabled
Registered
Stellaris planet routes
```

Expected result:

- The log says Stellaris compatibility is enabled.
- It registers one or more planet routes.

If Stellaris is not installed:

- This is okay. Starbound should fall back to the default overworld ↔ `stellaris:earth_orbit` route, but the destination dimension must exist or transfer will be skipped.

### Test 3: basic upward transfer

Use a disposable world.

1. Create or spawn a Sable simulated contraption in the Overworld.
2. Move the contraption upward until its logical pose Y is at or above `512`.
3. Wait up to one second. The detector checks every 10 server ticks.
4. Watch the log for:

```text
Transferring contraption from minecraft:overworld to stellaris:earth_orbit
Transfer complete to stellaris:earth_orbit
```

Expected result:

- The source contraption is removed from the Overworld.
- A matching contraption appears in `stellaris:earth_orbit`.
- Its X/Z should be preserved.
- Its destination Y should be around `128`.
- Its block contents should still exist.

Useful checks after transfer:

- Blocks are still part of the simulated contraption.
- No duplicate contraption remains in the source dimension.
- Server does not crash.
- Log does not contain `Destination load failed; leaving source contraption intact`.

### Test 4: failed destination safety test

This test checks the copy-before-delete protection.

1. Temporarily test with a route whose destination dimension does not exist, or remove Stellaris from a disposable pack while keeping the default route active.
2. Move a Sable contraption above Y `512`.

Expected result:

- Transfer should not complete.
- The source contraption should remain intact.
- The log should complain about missing destination level or destination load failure.

This confirms the bridge does not delete the source before a valid destination exists.

### Test 5: downward transfer

In orbit:

1. Move a transferred contraption down until its logical pose Y is at or below `-10`.
2. Wait up to one second.

Expected result:

- It routes back to the registered surface dimension.
- Destination Y should be around `600`.
- X/Z should be preserved.

### Test 6: player/entity rider test

This is expected to be imperfect right now.

1. Stand on or near the simulated contraption.
2. Trigger upward transfer.
3. Check whether the player/entities are moved to the destination dimension near the contraption.

Expected current result:

- Nearby entities may transfer, but this is still coarse.
- Riders/passengers may need more work.
- This test is mostly to collect behavior and logs.

## Known caveats and risks

### Entity transfer is still rough

The current entity collection checks nearby entities inside the Sable plot area. This is not the same as a perfect "entities physically attached to the contraption" model.

Risks:

- Some riders may not transfer.
- Some nearby entities inside the plot may transfer even if they are not intended riders.
- Passenger chains may need special handling.

Next fix:

- Add explicit rider/passenger capture.
- Preserve entity motion.
- Handle mounted players and contraption seats.

### The transition is atomic, not seamless

Current behavior moves the whole contraption at once when it crosses the threshold.

It does not yet support:

- half the ship in Overworld and half in orbit
- true portal-plane clipping
- continuous physics across the boundary

That is intentional for this milestone. A seamless transition is much harder and should come after the safe whole-contraption transfer works.

### Immersive Portals is not yet the trigger

Immersive Portals support exists as a scaffold, but transit is currently altitude-triggered through `ContraptionTransitDetector`.

Next fix:

- Detect Sable sublevels crossing an Immersive Portals plane.
- Use `Portal.transformPoint(...)` to compute destination pose.
- Transfer based on portal crossing instead of only altitude thresholds.

### Save/load behavior needs world testing

The transfer uses Sable's own serialized plot data and loads it into a free destination plot. It compiles, but it still needs in-game testing under real Sable physics conditions.

Risks:

- Sable may expect additional ticket or dependency state for force-loaded sublevels.
- Some internal Sable tracking systems may need a tick to settle after transfer.
- Complex contraptions with block entities may expose edge cases.

## What to do next

### Milestone 1: prove basic transfer

1. Launch the pack.
2. Confirm Create: Starbound loads.
3. Spawn a small Sable contraption.
4. Move it above Y `512`.
5. Confirm it appears in orbit with blocks intact.
6. Save and reload the world.
7. Confirm the transferred contraption persists.

Exit criteria:

- No crash.
- No source deletion on failed destination.
- Blocks survive transfer.
- Contraption persists after reload.

### Milestone 2: improve entity/rider handling

Implement:

- Better rider detection.
- Passenger tree transfer.
- Player position/rotation/motion preservation.
- Entity velocity preservation.
- Safer filtering so random nearby entities are not pulled along.

Exit criteria:

- A player standing/sitting on the craft transfers reliably.
- Mobs/items on the craft transfer reliably.
- Nearby unrelated entities do not transfer.

### Milestone 3: real Stellaris route behavior

Implement:

- Configurable route thresholds per planet/orbit.
- Correct destination height per Stellaris dimension.
- Oxygen/gravity handling for transferred living entities.
- Better fallback when a route points to an unloaded/missing dimension.

Exit criteria:

- Earth, moon, Mars, and other Stellaris routes work without hardcoding.

### Milestone 4: Immersive Portals crossing

Implement:

- Portal-plane detection for Sable sublevel bounding boxes.
- Destination pose transform using Immersive Portals portal transforms.
- Optional visible transition portals between surface and orbit.

Exit criteria:

- A contraption can cross a portal-like boundary and appear at the matching transformed destination.

### Milestone 5: polish for modpack use

Implement:

- Real config options instead of hardcoded thresholds.
- Commands for debug route listing and forced transfer.
- Debug logging toggle.
- Remove NeoForge MDK example item/block/config noise.
- Add crash-safe diagnostics when transfer fails.

Exit criteria:

- Usable in the Inventors modpack without developer-only setup.

## Useful log strings

Search for these in `latest.log`:

```text
Stellaris compatibility enabled
Registered
Stellaris planet routes
Transferring contraption
Transfer complete
Destination load failed; leaving source contraption intact
No destination SubLevelContainer
No source SubLevelContainer
```

## Current build status

Last known verification:

```powershell
.\gradlew.bat build --no-daemon --stacktrace
```

Result:

```text
BUILD SUCCESSFUL
```

