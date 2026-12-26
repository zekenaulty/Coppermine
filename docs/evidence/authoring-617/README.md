# Weaver's Rest, an independent cottage exercise

[Assignment #617](https://github.com/zekenaulty/Coppermine/issues/617) asked a fresh coding agent to design a two-storey house. A second evaluator tested the unmodified result in disposable worlds. This is a candidate only. Keep it out of village pools, reviewed batches and the shipping build.

Run the historical commands below in an isolated checkout at [456bdf71](https://github.com/zekenaulty/Coppermine/tree/456bdf718761539665beb2cf4d3c372b7c82dc89). Later builders produce a different stairwell. For the original and repaired routes on a current checkout, use the [#606 comparison](../stairs-606/README.md#reproduce-the-server-trials).

## Sealed first attempt

Astra · Builder received only the [skill](../../../.agents/skills/copperline-author/SKILL.md), [offline brief](brief.json) and documented tools in a session with no inherited conversation. The [task](task.txt) asked for an upstairs bedroom with a bed, stairs and a downstairs workstation. The brief omitted previous proposals and the worked example. The skill and packet generator were at cb6ee57081cf2292907f8688dc9d561108681212 on the PR. The [first and final design](design-01.json) compiled on the first attempt. No hints, revisions, model requests, admission or publication were needed.

The [builder report](builder-report.md), [diagnostics](stdout-01.txt), empty stderr, [exit status](returncode-01.txt), [provenance](provenance.json) and inputs were sealed before debrief. Only the paths in the [digest list](builder-seal.sha256) have been shortened. The receipt digest below covers compact JSON. The list covers file bytes.

From the root with [offline dependencies](../../content-authoring.md#verify-a-rebuild) installed, use a fresh path for each run. The original used `.local/blind617`. These commands repeat the submission without giving the builder a solution.

```sh
export COPPERMINE_OFFLINE=1
e=docs/evidence/authoring-617
d=$(mktemp -d)
(cd "$e" && sha256sum -c builder-seal.sha256)
python scripts/author_content.py brief astra --batch 6 --blind --instructions "$e/task.txt" --out "$d/brief.json"
cmp "$d/brief.json" "$e/brief.json"
python scripts/author_content.py agent astra --batch 6 --blind --instructions "$e/task.txt" \
  --from-brief "$d/brief.json" --design "$e/design-01.json" \
  --author 'Astra · Builder | OpenAI Codex subagent /root/builder | host OpenAI cloud workspace | Codex agent harness | GPT-6 based, exact variant unavailable' \
  --out "$d/attempt-01"
cmp "$d/attempt-01/provenance.json" "$e/provenance.json"
python scripts/author_content.py replay astra --batch 6 --blind --saved "$d/attempt-01" \
  --receipt-sha256 4da098ca3f48223e950663b741614ba675f1de81654331069b493619ac246cb3 --out "$d/replay"
diff -qr "$d/attempt-01/compiled" "$d/replay/compiled"
```

The independent replay at d31ddc08 matched every compiled file byte for byte, including 43 templates, the book and three layouts. The compressed cottage digest was `10279edcd17115c8bed6f69d6afe7428a9cf280a1b0931480f55f3631678a2d8`.

## What the design controls

The builder chose Tess Flax, a square river cottage with a garden front, a lantern and a bunkhouse. The prose describes stairs, a bed and a loom downstairs. The estate compiler supplies all block coordinates, routes, six stair treads, two beds upstairs, an open arch and a ground-floor smoker. Six looms are in the rear outbuildings. The bedroom and workstation exist, but this schema cannot require a particular floor plan or bind the story to a specific workstation. A new constraint like that needs compiler support and a separate compatibility decision. A valid proposal alone cannot prove navigation.

## Disposable overnight test

Use a provisioned Java 21 checkout with the quest resources and ModDev dependencies prepared. As for the [studio](../../dungeon-studio/README.md#run-a-native-trial), stage the matching ModDev asset metadata in `runs/house-617/build/moddev/minecraft_assets.properties` before excluding the download task. Only the opt-in [init script](../../../gradle/house-rehearsal.gradle) includes the [single test](../../../coppermine/src/housetest/java/dev/zythis/coppermine/HouseRehearsalGameTests.java). The existing headless suite cannot load an unadmitted template. The focused local server reads this one file outside the game resources and uses a new directory under `runs/house-617`. No client, operator save or shipping world is involved.

```sh
bash gradlew --offline --no-problems-report -x downloadAssets --project-cache-dir .gradle/house-617 \
  --console=plain -Pcoppermine -PcopperTests -I gradle/house-rehearsal.gradle \
  -PgameTests=archive617 -PhouseTemplate="$d/attempt-01/compiled/structure/astra/cottage.nbt" \
  -PhouseTrial="trial-$(date +%s)" runGameTestServer
```

Coordinates are relative to the unrotated template. A server player with normal collision dimensions follows horizontal waypoints with gravity and vanilla step height. The player cannot jump, fly, climb or break blocks. This tests collision clearance, without testing client inputs or graphics. The entry has no moving door to operate.

The test reserves the spare bed and competing job sites before spawning the template's single adult downstairs. It leaves one available upstairs bed and one downstairs smoker. The resident chooses her own job and home. The fixture advances the clock to dusk after work and to morning after at least 100 ticks asleep. It never moves, assigns or commands the resident after spawn. A new `LAST_WORKED_AT_POI` at that smoker is the work observation. Sleep requires actual sleep in the matching bed. Each run traces one UUID.

## Findings

[Two server traces](overnight.txt) cover the first rehearsal on d31ddc08 and the instrumented repeat on c7eb70cb, each with the opt-in fixture and the same candidate. Each passed one required GameTest in `archive617:0`. The repeat measures work on the exact game tick and records ground contact, fall distance and health. The profile now places build products under the disposable run root to keep them out of normal studio client discovery.

| Observation | First world | Fresh repeat |
| --- | --- | --- |
| Player outside → bedside → outside | 529 movements | 529 movements |
| Work before dusk, game tick | 605 | 301 |
| Ascent through stairwell, then asleep in bed, test tick | 1001 | 533 |
| Awake, test tick | 1108 | 645 |
| Return to same smoker, new work, game tick | 3316 | 1333 |

Both player routes cleared the 3×4 arch, 11×5 hall and 8×9 upper landing. These dimensions measure free width and headroom at the sampled points. Tess walked up and slept in the only available bed. She returned to work unaided in both worlds. **A clean stair descent remains unproven.** The AI took a shortcut through the open stairwell. In the repeat she dropped from the loft near x=27.5, z=24.5 onto the middle of the stairs and stepped off the side near x=26.6. Peak observed fall distance was 2.69 and health stayed at 20. The test's `down=true` records passage through the stairwell, not use of each tread. This is a route observation for [#606](https://github.com/zekenaulty/Coppermine/issues/606). Neither the schedule nor the job site stalled. No layout or gameplay fix is part of this exercise.
