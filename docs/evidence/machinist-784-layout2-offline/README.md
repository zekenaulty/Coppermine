# #784 · Milling House layout 2, offline structure check

**The drawing survived. The job rules did not.** On [landed #836](https://github.com/zekenaulty/Coppermine/commit/196745556e1b8bc4983dbc78ac030bf7dcb91bbf), the first ambiguity is the floor at local `(0,0,0)`. Its `F` rule allows a full cobblestone block. The existing `T` rule requires the exact stone-brick state. Both [display stone bricks](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L175-L194). Passing the same drawing with only that rule changed through the existing writer produced **identical compressed NBT**. A reader cannot choose between the [two acceptance rules](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L210-L243) from those bytes. This control changes only the rule and leaves every displayed block in place.

## Measured

[Decoded positions](cells.tsv) · [Hashes and results](observations.txt) · [Offline probe](replay.py) · [Java NBT reader](ReadStructure.java.txt)

| Input | Differences from the original | Outcome |
| --- | ---: | --- |
| Unchanged | 0 of 80 | 72 stored cells, 8 gaps, 7 palette entries |
| Cosmetic edit | 1 of 80 | Front corner roof at local `(0,4,0)`, NBT `(3,4,0)`. Spruce slab to brick slab, still bottom and dry |
| Reverted from the decoded edit | 0 of 80 | Restored the one state. Both the decompressed payload and the writer's gzip bytes matched the original |

The probe reads [the actual floor mill layers](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L62-L68) and [sample constants](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L175-L203) from the pin. The [south-facing preset](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionPlan.java#L90-L100) measures right, up from ground and forward. Right points west, so template XYZ is `(3-right, up, forward)`. The probe specifies default dry properties explicitly and uses the [repository writer](../../../scripts/village_schematics.py#L254-L267) with DataVersion 3955. Minecraft's `NbtIo` reads, rewrites and rereads the compressed file. Each returned tag must equal its input. The probe then compares palette-resolved states by coordinate, including missing positions, and re-encodes them. Palette indexes and compound key order have no rule meaning.

All three files kept 25 explicit air samples, including the inlet at `(1,2,2)`, separate from 8 omitted positions. The millstone at `(1,1,2)`, cog at `(1,1,3)` with `axis=y` and crank at `(1,2,3)` with `facing=up` survived. The millstone has no directional property in the drawing. The TSV's `sourceRule` comes from the Java source, never from the readback.

## What Dispatch needs to retain

- Explicit air identifies the marked positions under this convention. The [actual clearance check](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L210-L223) accepts empty collision and empty fluid. A literal air match would be stricter. Likewise the file records a fence sample without its wall alternative. The current format carries examples and orientations. It carries no public works rule IDs or revision.
- Keep an immutable base identified by job, layout version and drawing revision, including the corner, cell roles and matching and payment rules. For a known base and one edit, store the local cell, changed sample and explicit intent. **Example only** inherits `R`. **Changed cost** must specify the allowed material or rule and amount, e.g. exactly one brick slab. [Inspection](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBlueprint.java#L221-L223) accepts planks, slabs or stairs for `R`. [Automatic building](../../../coppermine/src/main/java/dev/zythis/coppermine/ConstructionJob.java#L252-L275) accepts safe planks or slabs. Neither makes a brick slab mandatory just because it is shown. A full second rule map is unnecessary if the immutable base is retained.
- Pin the resolved revision when issuing a sheet and keep it through recovery, lot records and upgrades. Keep [unversioned and v1 sheets raised](../../../coppermine/src/main/java/dev/zythis/coppermine/WorkshopLot.java#L26-L33) and existing v2 sheets on their original drawing. The [board reissue path](../../../coppermine/src/main/java/dev/zythis/coppermine/VillageBoard.java#L330-L337) already protects the layout choice. A new edit or revert should affect fresh issues only. Without a known base or explicit intent, stop before changing costs.

This is an offline projection from pinned source. It does not run block registration, placement, a world, a game client, player inventory, the linked table or live editing. The costs and predicate distinctions above are source findings. No payment or inspection was executed. The previous plot-lookup finding stands.

## Replay

Use the evidence commit with its parent `196745556e1b8bc4983dbc78ac030bf7dcb91bbf` available to Git. Use Python 3.11+ and JDK 21. Point `MODDEV` to an existing private offline ModDev build cache for NeoForge 21.1.268 / Minecraft 1.21.1 with its absolute library paths valid. The run used Python 3.12.14 and OpenJDK 21.0.13.1. No game server task runs.

```bash
set -euo pipefail
e=docs/evidence/machinist-784-layout2-offline
export NBT_CP="$MODDEV/artifacts/neoforge-21.1.268.jar:$(paste -sd: "$MODDEV/gameTestServerLegacyClasspath.txt")"
mkdir -p .local
python3 -B "$e/replay.py" | tee .local/readback.txt
run=$(awk '$1=="files" {print $2}' .local/readback.txt)
cmp "$run/cells.tsv" "$e/cells.tsv"
cmp "$run/unchanged.nbt" "$run/reverted.nbt"
cmp "$run/unchanged.native.nbt" "$run/reverted.native.nbt"
```

The reader uses only local libraries. Each run creates a fresh ignored directory under `.local`. Compare decoded states and raw hashes across environments since gzip headers can vary by Python version.
