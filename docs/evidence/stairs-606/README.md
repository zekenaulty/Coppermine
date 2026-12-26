# Village stairs and the overnight route

[Repair #606](https://github.com/zekenaulty/Coppermine/issues/606) · [Control #617](../authoring-617/README.md) · [Baseline inventory](../../capabilities/villages.md)

Start at [456bdf71](https://github.com/zekenaulty/Coppermine/tree/456bdf718761539665beb2cf4d3c372b7c82dc89). Coordinates below refer to local blocks before rotation. Foot height on a full floor is one block higher than the floor. The templates establish which plans had a ladder or a shortcut. They cannot identify the building an earlier player actually saw.

## Disposition of every affected layout

| Family | Packaged names | Route and limits |
|---|---|---|
| Landfall | armorer, cartographer, farmer, fisherman, fletcher, librarian, mason, shepherd, toolsmith | All nine 13 × 15 × 12 cottages had six ladder blocks at X9 Z2. A five-step flight now climbs east at Z2 from X3 to X9. Turn south to enter the loft. The two downstairs beds share an aisle at X8. Keep the trade station at X3 Z6, the resident, the open arch and the three roof designs. |
| Astra inn | inn | Replace the X37 Z26 ladder with two lanes at X39–40. Climb south 6, 6 and 3 steps with a level return aisle at X37. Visit the bed at X35 Z22 on each floor. Shift four barrels one block into the partition with their faces toward the aisle. Keep the last approach open through the low ceiling. Only the separate roof deck on the studio battlements variant needs a utility ladder. |
| Astra bedroom halls | inn (main and west), gate (west), barracks, mayor | Guard the three open edges of each six-step well. Leave both landing lanes open. Six east-facing barrels had sealed the gate's west passage. Raise those stores over the passage to leave two full blocks of headroom. The approaches are arches. No door leaf needs to swing across a landing. |
| Astra workshops | crushing_house, dungeon_supply, freight_yard, gardener_yard, lumber_mill, ore_mill, refinery_crew, wash_crusher, wash_mill, washhouse | Same hall guards at the packaged one-block offset. Y8 bedrooms remain stair-accessible. The separate Y8–13 attic ladders, machinery, original empty volumes and residents stay in place. |
| Assembled towns | crown, highland, river | Rebuild the affected embedded halls and inn at their existing parcels and rotations. The layout ledgers and cast stay unchanged. |

Other plots keep their original payloads. Beacon, signal, watchtower, windmill, turrets, mill gearing, galleries and workshop service access have no new bedroom route. The base sand mill, ore mill, ore crusher, wash mill and wash crusher have ground beds. The two direct vanilla ladder references (plains_small_house_5 and plains_temple_4) have no higher sleeping floor. See the [inventory procedure](../../capabilities/villages.md) for the survey of 119 mod templates and 36 direct vanilla houses.

**Existing worlds.** This changes the resources used for new placements. Already placed blocks, saved residents, beds and job memories stay as saved. A later placement can use a newer plan in the same world. No conversion, chunk deletion, saved-house replacement or POI rewrite is part of this change. Run these checks only on fresh disposable worlds.

**Scope of the diff.** Comparing cell states and tags with 456bdf71, each starter house changes 57 positions. Each bedroom workshop changes 94, barracks 98, gate 28, mayor 150, inn 472 and each town 720. In all 26 templates the original dimensions, data version and entity data match. None of the changed locations carried block entity data in either input. The rest of the template tree, the five Landfall loot files and the three town layout ledgers stay untouched.

## Rebuild and review

Use the [offline authoring environment](../../content-authoring.md#verify-a-rebuild) with Java 21, matching ModDev assets, the pinned Python wheels and an already compiled client-extra JAR. Run from the repository root.

```sh
export COPPERMINE_OFFLINE=1
d=$(mktemp -d)
base=456bdf718761539665beb2cf4d3c372b7c82dc89
data=coppermine/src/main/resources/data/coppermine
git archive "$base" scripts docs/village-studio docs/evidence/authoring-617 "$data" | tar -xC "$d"
python scripts/verify_authoring.py --base "$base"
```

The offline gate regenerates Landfall in an empty directory and replays the eight Astra batches. Compare decompressed bytes before copying. Ignore gzip-only changes. The [stair mapping](../../../scripts/village_stair_parents.json) holds the new decompressed SHA-256 and the **old** cell and palette counts for each affected plot. Bounds stay equal. The [original pins](../../../scripts/village_parents.json), request hashes, input decisions and revision receipts are unchanged. A replay accepts a whole historical, renamed or repaired parent. Mixing those editions fails. Only the historical request uses the old counts and original compressed hashes. A new brief reads actual measurements and bytes. The [#383 control](../../capabilities/authoring.md#review-worlds-and-historical-controls) also verifies the pre-repair namespace conversion.

## Reproduce the server trials

The [opt-in fixture](../../../gradle/house-rehearsal.gradle) stays outside shipping and the hosted GameTest set. Assemble both copies of the [sealed choice](../authoring-617/design-01.json) with their respective compilers. Neither candidate goes into any pool. Keep the original assignment and receipts sealed.

As in the [native studio procedure](../../dungeon-studio/README.md#run-a-native-trial), stage matching asset metadata before excluding the download task. Compilation alone does not create this file. Set `ASSET_PROPERTIES` to the absolute path of the prepared headless profile’s `moddev/minecraft_assets.properties` if it is outside this checkout. Use fresh trial names and finish one launch before starting the next in the same checkout.

```sh
for version in before after; do
  tree=$PWD
  if [ "$version" = before ]; then
    tree=$d
  fi
  (cd "$tree" && PYTHONPATH=scripts python -c '
from pathlib import Path
import json,sys
from village_astra_build import estate
design = json.loads(Path("docs/evidence/authoring-617/design-01.json").read_text())
sys.stdout.buffer.write(estate("cottage", design["designs"]["cottage"]))') > "$d/$version.nbt"
done

mkdir -p runs/house-617/build/moddev
cp "${ASSET_PROPERTIES:-build/copper-tests/moddev/minecraft_assets.properties}" runs/house-617/build/moddev/
rehearse_house() {
  profile=$1
  shift
  bash gradlew --offline --no-problems-report -x downloadAssets --project-cache-dir .gradle/house-617 \
    --console=plain -Pcoppermine -PcopperTests -I gradle/house-rehearsal.gradle \
    -PhouseTrial="trial-$(date +%s)-$profile" -PgameTests="$profile" "$@" runGameTestServer
}
rehearse_house archive617 -PhouseAfter=false -PhouseTemplate="$d/before.nbt"
rehearse_house archive617 -PhouseAfter=true -PhouseTemplate="$d/after.nbt"
rehearse_house stairs606 -PhouseBaseline="$d/$data/structure" --max-workers=2
```

The player moves under normal server collision and step-height rules with horizontal input and gravity. Each round trip goes back through the same waypoints. The villager has its own Brain. Test setup reserves competing jobs and the spare bed, then advances the clock at work and after at least 100 ticks of sleep. The initial spawn, controlled POI availability and clock changes are fixture setup. There are no assigned memories, scripted AI moves or forced work events. For each direction record actual support underfoot, in order. Track native fall distance, vertical descent between ground contacts and health separately. A second work event requires the same adult's fresh LAST_WORKED_AT_POI tick near the exact smoker, with the matching profession and job memory.

## Observations

[Selected server observations and grouped placement counts](observations.txt)

On Minecraft 1.21.1 with NeoForge 21.1.268, superflat seed 0, each trial used a new GameTest directory. Two old placements first confirmed the farmer's six ladder blocks and inn's 21. In the final placements the standing player completed 104 round trips on 56 placements. Each of the four rotations covered all nine trades, the gate, mayor, barracks, ore mill and inn. Both inn stair lanes reached all three upper bed aisles, with separate routes to both hall bedrooms. The maximum drop between contacts on these walks was 0.5 block. The gate run initially hit a test-chamber barrier at its Z28 boundary. Moving the entire matrix above that shell retained the same street and bedside targets.

| Unrotated Weaver's Rest | Work events (game ticks) | Sleep and wake (test ticks) | Supported rows up / down | Largest descent fall distance / drop | Minimum HP |
|---|---|---|---|---|---|
| Sealed control | 306 → 1359 | 573 → 685 | 1–5 / 3 only | 2.695 / 3.000 | 20 |
| North-facing outer flight, first | 300 → 2413 | 567 → 672 | 1–6 / 6–1 | 0.464 / 0.500 | 20 |
| North-facing outer flight, repeat | 301 → 6904 | 4477 → 4593 | 1–6 / 6–1 | 0.464 / 0.500 | 20 |
| Near flight, first observer flagged later movement | 913 → 1827 | 991 → 1094 | 1–6 / 6–1 | 0.464 / 0.500 | 20 |
| Near flight, repeat | 304 → 905 | 440 → 554 | 1–6 / 6–1 | 0.464 / 0.500 | 20 |
| **Final, explicit exit landings** | **300 → 1221** | **391 → 502** | **1–6 / 6–1** | **0.464 / 0.500** | **20** |

Upper rails alone still let a resident exit sideways at the third tread. The wide sleeping halls now ascend north towards the bedrooms with a glazed partition beside the lower flight. The barracks table, seats and three workstations move one block towards the aisle to clear it. Narrow west wings keep their original direction and table. The overnight player used all six steps in each direction even on the old geometry. A successful player walk and a successful work event alone would both have missed the drop.

The outer flight passed twice but the second villager spent 4,235 ticks between dusk and sleep. A nearer flight at X20–21 beside the dining area shortens that path in wide cottages, inns and mayors’ halls. Keep the outer position in barracks and workshops to clear workstations and the attic. Both first trials with the closer flight took 163 ticks from dusk to sleep. In one, the observer kept tracking the resident's later wandering after all six descent contacts and flagged another approach as a shortcut. The final observer requires the exit landing itself before ending the traversal. Fall distance and health remain under observation until the second work event. The final trip took 171 ticks from dusk to sleep with support at (20,6,21) on arrival and (20,0,28) on return.

The overnight trial measures one adult and one bed/job pair. Timing varies with autonomous pathfinding. A temporary path search failure can precede a complete trip. The test requires ordered ground support on six stair blocks and rejects drops above one block. It permits the villager's normal movement between contacts. These are server collision and AI observations. They do not measure client input, rendering, crowds, every town's AI schedule or every seed.

## Survival client

One farmer cottage, no rotation. The disposable McBotty pair ran Coppermine 0.41.0 at [7a71811d](https://github.com/zekenaulty/Coppermine/tree/7a71811d3faa94fd4123dbb3b3819457dc06349d) with an intermediate structure overlay. JAR SHA-256 `827867492530790fd75afcc67584ae9aecd64b217c0262f1c1019e35ad45e4b0`. The farmer bytes match this change exactly. Other layouts changed later. Use the server trials for those. This client test does not establish how often the building generates or how the stairs feel.

A separate observer judged ground, west, east and loft views of two plots before opening the [blind mapping](../../../tools/mcbotty/blind.py). They identified A's straight enclosed stair, the fence beside the upper opening and B's ladder near the bed. They could not establish head clearance or the route from the frames alone. Each linked view looks at that plot's access from below.

| Plot and view | Farmer NBT SHA-256 | Frame action | Game ticks |
|---|---|---|---|
| [B, east ladder](B-east.png) · 456bdf71 | `f4acb5c9493dcfff1c0d8b5c992f4c7078ba38487d35e18082934a401c712c74` | `e188d3500a1a` | 10422–10449 |
| [A, west stair](A-west.png) · repaired | `54dd1a7af490685dfffc45b082c56f908d6dbc519687e53792a1a3bf6919e27d` | `9267813d9cf9` | 9954–9962 |

### Repeat the walk

1. Start a new disposable [McBotty pair](../../../tools/mcbotty/README.md#two-players) on loopback. Use a superflat server, seed 606, clear noon, Peaceful, daylight cycle and mob spawning off. Disable auto-jump before launch. Join as QA_Steps in Survival. We started with the written book, zero XP and no effects. No quest progression was required or measured.
2. In loaded chunks on this new server, run `place template coppermine:landfall/farmer 16 -60 0` once. Position the player with `tp QA_Steps 22.5 -59 11.5 180 -8` and wait for grounded feet. Check `attribute QA_Steps minecraft:generic.step_height get` reads 0.6. Placement and starting position are injected setup.
3. Add fresh scoreboard objectives with criteria `minecraft.custom:minecraft.jump`, `walk_one_cm`, `climb_one_cm`, `fly_one_cm`, `sprint_one_cm`, `fall_one_cm` and `damage_taken` using that same prefix. For example, `scoreboard objectives add qa0 minecraft.custom:minecraft.jump`. Initialize missing scores to zero and record `scoreboard players get QA_Steps qa0` and the other six immediately before and after the walk. Keep control teleports outside those readings.
4. Run the following from the repository root with a new evidence directory. Keep the private logs, stop the client and server and check both have exited.

```sh
python tools/mcbotty/scenarios/landfall_loft.py \
  --game-dir runs/qa-client-stairs606 --evidence .local/mcbotty/farmer-walk
```

The [script](../../../tools/mcbotty/scenarios/landfall_loft.py) sends only look and forward inputs. Check action receipts, grounded stops and the independent server deltas. The expected path goes north through the arch, west across the aisle, north to the foot, east up five stairs, south onto the loft and across it both ways. Return down the same flight and turn south to the lower aisle. A software-rendered frame can span several game ticks. The pilot overshot small targets and once walked onto a bed when trying to line up with the street again. The script checks regions and ends in the aisle. The server matrix checks the reverse exit.

### Client observations

An early reading included the control teleports, so we discarded it. A bounded pilot then recorded 5,175 cm with zero additional jumps. The final script (SHA-256 `5185cd8bc85f58207b776e4ce03afec79ca183fe7471e84f29d8ffda021da6ad`) completed ten grounded legs with ten forward press/release pairs, 19 looks and nine frames. The [upper landing](08-descent.png) shows the fence, open end and farmer below, action `7ff2b230ccda`, ticks 13769–13809.

| Server counter | Before | After |
|---|---:|---:|
| Walk, cm | 14235 | 19862 |
| Jumps | 2 | 2 |
| Climb, flight, sprint and fall, cm each | 0 | 0 |
| Damage taken | 0 | 0 |
| Health | 20 | 20 |

Client feet at rest, rounded to two decimals, confirm the height change. Start (22.5, −59, 11.5) at tick 12665, foot (19.3, −59, 2.3) at 13014, top (26.7, −54, 2.3) at 13109, far loft (18.3, −54, 8.12) at 13405, same top at 13716, same foot at 13955, lower aisle (19.3, −59, 5.7) at 14134. The counters measure this player's trip. The separate resident test measures each supported row and the actual drop.
