# Which building owns the stairs?

[Capability map](README.md) · [Village skill](../../.agents/skills/copperline-villages/SKILL.md) · [#606 implementation criteria](https://github.com/zekenaulty/Coppermine/issues/606)

**First reproduce the template ID.** At [fc7c0a37](https://github.com/zekenaulty/Coppermine/tree/fc7c0a3786d5832afe7140482720e0cbd153d6a0) the nine starter cottages share one loft ladder. The Astra inn has beds on ladder-served tower floors. The similarly named Astra cottage has a stair flight and no ladder. The issue gives no seed, coordinates or view identifying a particular bad flight. These are static findings for the repair worker. No resident, player or placed-world pass is claimed.

For current placements use the [#606 repair inventory, controls and in-game route checks](../evidence/stairs-606/README.md). The survey and ladder counts below describe the earlier release.

## From street to floor plan

| Where the building appears | Follow these inputs to their consumer | V · Observed in shipped structures |
|---|---|---|
| Sky or Ocean first home | [Landfall builder](../../scripts/landfall.py#L145-L263) → [landfall](../../coppermine/src/main/resources/data/coppermine/structure/landfall) → [cottages and commons](../../coppermine/src/main/java/dev/zythis/coppermine/ExplorationSettlements.java#L113-L147). Seed, center and environment select three distinct trades, including food and a specialist. The sockets use `Rotation.NONE`. [Hub requests](../../coppermine/src/main/java/dev/zythis/coppermine/VillageLandfall.java) and [standalone homes](../../coppermine/src/main/java/dev/zythis/coppermine/IslandHomestead.java) lead here. | **Inspect all nine together.** Gable = armorer, farmer, fletcher, librarian. Dormer = fisherman, shepherd, toolsmith. Hip = cartographer, mason. Each 13 × 15 × 12 cottage has a south-facing ladder at (9,1–6,2), through the Y=5 loft. Both beds and the trade block are downstairs. At Y=4 the stairs are upside-down trim. Roof stairs start at Y=7. No stair flight serves the loft. |
| Astra estates and towns | [Astra builder](../../scripts/village_astra_build.py#L224-L248) reuses [Site.hall](../../scripts/village_landmarks.py#L201-L239) and [Site.tower](../../scripts/village_landmarks.py#L277-L320). [Island placement](../../coppermine/src/main/java/dev/zythis/coppermine/ExplorationSettlements.java#L266-L290) rotates eligible plots and approaches. [Creative tour](../../coppermine/src/main/java/dev/zythis/coppermine/AstraVillage.java) also places large fort centers. | **Inn** has a ladder at (37,1–21,26), with green bed heads at (35,Y,22) for Y=1,7,13,16. Inspect upper rooms in the plot and assembled crown, highland and river copies. **Cottage** has a southbound flight at X=27–28 from Y=1,Z=22 to Y=6,Z=27. Use as a stair control. Farm has no ladder. |
| Other civic plots | [Citadel phases](../../scripts/village_citadel.py) and [town houses](../../scripts/village_towns.py) add keep flights, turrets and haylofts. [Town tower roles](../../scripts/village_towns.py#L49-L66) furnish the lower chamber, even for a dormitory. | Barracks, mayor and gate have upper beds and a tower ladder in the same file. Trace the actual bedroom route before changing it. Mill, stars, tower, townhall, keep and stables have ladders but no beds. Check occupied rooms separately from observation towers, haylofts and wall access. |
| All 25 Astra workshop plots | [Inventory and batches](../../scripts/village_astra.py#L22-L48) select five jobs, two works, 17 district buildings and the fitter. [workshop](../../scripts/village_astra_build.py#L153-L221) adds a two-storey hall and ladder to an attic, [upper_range](../../scripts/village_astra_build.py#L84-L150) adds separate service access. An extra turret or perch and the embedded original can also contribute ladders. | Every one has the attic column at packaged Y=8–13. Crushing house, dungeon supply, freight yard, gardener yard, lumber mill, ore mill, refinery crew, wash crusher, wash mill and washhouse have bed blocks at Y=8. Check the hall flight to that floor separately from the attic. Preserve every original cell at (27+x,1−entranceY+y,14+z), including machine clearances. |
| Base workshops and utility sites | [Sand mill](../../scripts/village_house_mill.py#L110-L127) gives access to gearing. [Tall district sheds](../../scripts/village_schematics.py#L219-L228) add narrow railed galleries. | Sand mill at (11,2–4,0), ore mill and ore crusher at (1,1–6,2), wash mill and wash crusher at (1,1–10,2) have beds only at ground level. Check service access without blanket replacement. The other Landfall ladder hits are beacon, signal, watchtower and windmill. |
| Survey village pools | [Homes](../../coppermine/src/main/resources/data/coppermine/worldgen/template_pool/expedition/v1/homes.json) and [workshops](../../coppermine/src/main/resources/data/coppermine/worldgen/template_pool/expedition/v1/workshops.json) reference vanilla templates. Check the locked client resources as well as the mod. | Of 36 distinct direct vanilla `/houses/` references across the expedition pools, only `plains_small_house_5` (4,2–4,2) and `plains_temple_4` (4,1–10,4) contained ladders. The former has beds at Y=2 only, the latter none. Neither comes from the cottage builder. |

## Reproduce the inventory

Use the [authoring environment](README.md#offline-baseline) and a matching client-extra JAR from [compileJava](verification.md#what-a-pull-request-runs). The audit read all 119 files under the shipping data structure root, then the direct vanilla references. It found ladder blocks in 38 Astra, 13 Landfall and five base village templates. This excludes Ponder copies, review ZIPs, player exports and third-party generation. The probe reports columns and bed **halves**, without guessing the purpose of a room.

```sh
python - <<'PY'
from collections import Counter, defaultdict
from pathlib import Path
import gzip, io, json, zipfile
import nbtlib

data = Path("coppermine/src/main/resources/data/coppermine")
root = data / "structure"
def show(key, t):
    columns, beds = defaultdict(list), Counter()
    for b in t["blocks"]:
        x, y, z = map(int, b["pos"])
        name = t["palette"][b["state"]]["Name"]
        if name == "minecraft:ladder":
            columns[x, z].append(y)
        if name.endswith("_bed"):
            beds[y] += 1
    print(key, dict(beds), {k: sorted(v) for k, v in columns.items()})

for path in sorted(root.rglob("*.nbt")):
    show(path.relative_to(root), nbtlib.load(path))
refs = {row["element"].get("location", "")
        for path in (data / "worldgen/template_pool/expedition/v1").glob("*.json")
        for row in json.loads(path.read_text())["elements"]}
jar = "neoforge-21.1.268-client-extra-aka-minecraft-resources.jar"
with zipfile.ZipFile(Path("build/copper-tests/moddev/artifacts") / jar) as archive:
    for key in sorted(refs):
        if key.startswith("minecraft:") and "/houses/" in key:
            raw = archive.read("data/minecraft/structure/" + key.split(":")[1] + ".nbt")
            show(key, nbtlib.File.parse(io.BytesIO(gzip.decompress(raw))))
PY
```

## Which checks would catch a bad flight?

1. **Record the failed trip.** Name the generator, template, pool, seed, origin, rotation, style, game mode and room use. Photograph both landings and the door in both states. Compare the same coordinates in authoring cells, decoded NBT and an untouched fresh placement after terrain, palette and neighbor passes. An [awning once lost to a later terrain pass](../village-studio/islands/README.md#first-landfall-and-expeditions) makes that last comparison important.
2. **Every rebuild.** Extend [Landfall's checks](../../scripts/landfall.py#L408-L439) beyond footprint, bed halves, POI, resident count and the two-cell entrance strip. Give each habitable floor approach and destination coordinates. From the street require a continuous walk to each landing, bed side, job and work area, and back. Check tread orientation, half and corners, support, full body clearance along movement, usable turns and door sweep. Exclude ladders, jumps, drops, squeezing and block changes. Keep utility exceptions explicit. Add negative fixtures for a reversed tread, low beam, blocked top or bottom and door collision.
3. **Reuse with limits.** [Site.audit](../../scripts/village_landmarks.py#L468-L500) and [negative tests](../../scripts/village_landmarks_test.py#L51-L63) already reject blocked approaches and sealed stair heads. The flood searches from one point within 45 × 39 and Y=0–6, allows any ascending stair by suffix, treats ladders as open space and lacks a return proof. It cannot certify the inn tower. [Pilot tests](../../scripts/village_studio_test.py#L50-L65) inspect a fixed flight and landing. [Ward tests](../../scripts/village_citadel_test.py) check a level wall walk and socket rotations. [Astra tests](../../scripts/village_astra_test.py) check cast, protected machinery and approaches. Test the final packaged lot too.
4. **Native regression.** Use [IslandStartGameTests](../../coppermine/src/testmod/java/dev/zythis/coppermine/IslandStartGameTests.java) and [VillageJobGameTests](../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageJobGameTests.java) for placement and functional controls. Exercise all four rotations in fixtures even for fixed starts. Assert connected railings before disturbing neighbors, across chunk boundaries and after reload. [#573](https://github.com/zekenaulty/Coppermine/issues/573) → [#575](https://github.com/zekenaulty/Coppermine/pull/575) fixed joins through [BlockConnections](../../coppermine/src/main/java/dev/zythis/coppermine/BlockConnections.java) and [SurveySeamPiece](../../coppermine/src/main/java/dev/zythis/coppermine/SurveySeamPiece.java). That work covers fences, panes and bars. Stair geometry and open doors need their own collision tests.
5. **Live acceptance for #606.** Use [disposable McBotty](verification.md) to walk fresh before/after builds with auto-jump off, normal movement both ways and no intervention. Watch a resident actually reach work, return and sleep on schedule. Include a turn, a compact loft and a rotated estate. Keep coordinates, frames, failed controls and each variant's disposition. Existing generated blocks stay put. Test new chunks separately and leave occupied saves alone.

[Rebuild the sources and replay saved designs](authoring.md) · [Follow stairs into a playable encounter](encounters.md)
