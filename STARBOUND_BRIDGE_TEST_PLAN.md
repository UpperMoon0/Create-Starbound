# Create: Starbound Bridge Test Plan

Create: Starbound transfers Sable / Create Aeronautics simulated contraptions
between dimensions. Space routes are owned by the active space-mod integration;
Starbound does not register a default route or guess dimension identifiers.

## Current migration state

- Cross-dimension sublevel serialization and transfer remain implemented.
- Entity position, velocity, vehicle links, and contraption physics state remain
  preserved during transfer.
- `SpaceRouteRegistry` starts empty and accepts explicit surface/orbit pairs.
- Automatic altitude transit only runs in dimensions registered by an
  integration.
- Environment-specific gravity and atmosphere behavior is left to the
  destination mod.
- The Create: Cosmonautics adapter and its transition semantics are the next
  integration milestone.

This means automatic transitions are intentionally inactive until that adapter
registers routes. This is safer than retaining a fallback destination from the
previous space-mod integration.

## Build checks

From the project root:

```powershell
.\gradlew.bat compileJava
.\gradlew.bat build
```

The build must complete without optional space-mod libraries on the classpath.

## Transfer regression test

Use a disposable world with Create, Create Aeronautics, Sable, and the active
space-mod integration installed.

1. Register a valid surface/orbit route through the integration.
2. Assemble a simulated contraption containing blocks, block entities, seats,
   and Create kinetic components.
3. Add a player, a non-player living entity, and a vehicle/passenger pair.
4. Give the contraption linear and angular velocity.
5. Cross the configured ascent boundary.
6. Confirm the source sublevel is removed only after the destination sublevel
   loads successfully.
7. Confirm blocks, block-entity data, pose, velocities, display name, user data,
   entities, and passenger links survive.
8. Cross the descent boundary and repeat the same checks in reverse.

Expected log sequence:

```text
Queueing contraption transit <source> -> <destination>
Transferring contraption from <source> to <destination>
Transfer complete to <destination>
```

## Failure-safety test

Register a route whose destination level is unavailable, then cross its boundary.

Expected result:

- No source data is deleted.
- No partial destination contraption remains.
- The server continues running.

Force a destination allocation or deserialization failure in a disposable test
environment and verify the same copy-before-delete guarantee.

## Create: Cosmonautics adapter acceptance criteria

- Uses supported Cosmonautics APIs or extension points rather than reflective
  implementation access.
- Derives transitions from Cosmonautics universe and dimension data.
- Does not duplicate gravity, atmosphere, or entity-environment handling already
  performed by Cosmonautics.
- Registers and clears routes at the correct server lifecycle points so worlds
  and datapack reloads cannot retain stale routes.
- Covers overworld, moon, deep-space, and custom datapack celestial bodies.
- Preserves the copy-before-delete guarantee on every transition.
