# Remaining GameTest placement collisions in #275

Separate investigation on [615209c8](https://github.com/zekenaulty/Coppermine/commit/615209c896f824d2ed05b139a11af5e8544465d7), December 29, 2026. [PR #829](https://github.com/zekenaulty/Coppermine/pull/829) carries only the Sky height change. The [original overwrite replay](https://github.com/zekenaulty/Coppermine/issues/275#issuecomment-8197999805) covers the pre-fix failure and the 200-tick control.

**Sky clears every other recorded builder at the new height.** The six recorded sets span relative Y 137–167 for Sky and at most 132 for the other five. Two other fixture pairs can still write to the same blocks. Both produced real state changes under controlled placement while every selected test passed.

## What changed in the disposable worlds

[Observed server lines](observations.txt) come from five fresh filtered Java 21 GameTest worlds. Positions are disposable. The deltas below use the second named room's grid origin minus Stone's grid origin.

| Placement and construction order | Measurement after the second build | Required tests passed |
| --- | --- | --- |
| Ordinary `world_starts` with a write observer | Recorded six sets of unique addresses | 19/19 |
| Hold (+52, 0, 0), Hold then Stone | 550/700 states changed. The exit gate became stone. | 5/5 |
| Hold (+52, 0, 0), Stone then Hold | 550/700 changed. The same position went from stone to the exit gate. | 5/5 |
| Hold (+13, 0, 0), Hold then Stone | 0/700 changed. The gate survived. | 5/5 |
| Homestead (−147, 0, +22), homestead then Stone | 2,225 addresses shared, 1,712 states changed | 9/9 including seven empty spacers |

At four columns the Hold center is (−6, −2, +2) from the cave center. The full 10 × 7 × 10 room lies in the Stone fill. The probe reads already resident chunks and compares block states across the two builds, including the gate four blocks south of center. The tests check their rooms immediately. They can each finish successfully before another builder overwrites the result.

Homestead needed a wider preceding row in the layouts examined. The staged example used seven actual `village_lot` templates as spacers, then Stone in the last column and homestead at the start of the next row. It demonstrates the geometry. It does **not** show that CI put those templates in that order, that a real CI test failed from this pair, or that player worlds are affected.

## Replay the measurements without Minecraft

From the repository root with Python 3.11 or newer, run

```sh
D=docs/evidence/placement-275
python3 "$D/audit.py" --all
```

The CSV stores inclusive spans of Z and Y for each relative X. The replay expands them to sets of unique positions, checks counts and intersects all 15 pairs at each possible relative shift. Each detail line gives the two names, second grid origin minus first in X and Z, and the shared count. Removing `--all` prints just the summaries. The extra translated-down comparisons model the old height using the recorded shape.

| Beginning of the 19-room batch | Distinct relative shifts | Stone / Hold | Stone / homestead | Sky / any |
| --- | ---: | ---: | ---: | ---: |
| Fresh row | 64 | 9 | 0 | 0 |
| One preceding test_room | 62 | 9 | 0 | 0 |
| Three preceding test_rooms | 60 | 9 | 0 | 0 |
| All prefixes of zero to seven current templates combined | 964 | 29 | 27 | 0 |

These counts describe distinct offsets under arbitrary permutations. A shorter filtered batch uses a subset of the same slots. Frequencies and actual pair ordering cannot be inferred. [Run 52596640890](https://github.com/zekenaulty/Coppermine/actions/runs/52596640890) and [run 52624925577](https://github.com/zekenaulty/Coppermine/actions/runs/52624925577) logged 67 and 81 test slots before `world_starts:0`, respectively. Both immediately followed four `village_plants` rooms using `test_room`, giving the three- and one-room cases above. Neither admits the homestead collision under that layout.

The pinned NeoForge 21.1.268 GameTestServer constructs StructureGridSpawner with eight columns and clearing between batches disabled. The runner advances X by template width plus five and Z by maximum depth in the row plus six. There are three unrotated template sizes in use. Their X and Z advances are (13, 14), (21, 22) and (29, 34). Only the sum of preceding widths with gaps and the largest depth matter to the next position. All 19 rooms in this batch use `test_room`.

## Reproduce in approved disposable QA only

Each patch is a **standalone temporary** probe for a separate clean disposable checkout at the pin above. Keep this evidence directory outside those checkouts and set `D` to its absolute path. Use a fresh local GameTest world and the prepared offline Java 21 environment per run. Apply just one patch, choose its filter below, then run from the checkout root.

```sh
git apply --check "$D/$probe.patch"
git apply "$D/$probe.patch"
bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests runGameTestServer "-PgameTests=$filter" --console=plain
```

- Set `probe=trace` and `filter=world_starts` to record the natural batch. Run `python3 "$D/audit.py" --trace runs/coppermine-gametest` to compare all six uncompressed sets against the CSV. The observer records calls to the four-argument Level.setBlock on the server thread during the marked builder intervals, relative to each room's absolute zero. Repeated writes collapse and attempts can include unchanged states.
- Set `probe=hold` and `filter=theskystartisstocked,thestonestartisacompact,dungeonholdsfitonechunk,thehubplazahas,homesteadsclaimseparate`. For the reverse run change `holdFirst = true` to `holdFirst = false` in a copy of the patch. For the one-column control use the original hold-first patch and change `add(4,hold)` to `add(1,hold)` and `13*4-58` to `13*1-58`. The second builder waits for the first sample so that asynchronous room readiness cannot reverse the order.
- Set `probe=prefix` and `filter=layoutprefix,thestonestartisacompact,homesteadsclaimseparate` for the wider-row demonstration. The seven extra methods supply only the row geometry. They have no place in CI totals or floors.

## Limits and next step

The measured builders were Sky, the compact Stone cave, Dungeon Hold, the hub homestead, the hub plaza and fresh homes. The 13 other `world_starts` placements were screened from source. The grove is at +2,048 X, the village starts near (+262,144, −262,144) and eleven survey or dungeon scopes use distinct chunk-aligned offsets from 32,768 to 912,384. The three `island_starts` pairs start at +4,096, +4,608 and +5,120 X, with ocean +160 from its partner and a 32-block covered radius. These remote placements were not traced exhaustively.

The recorded sets describe one synchronous construction per builder. Different generation, delayed writes, entities, shared state, unrelated batches and other runners are outside the proof. No new tickets, gameplay changes or test exclusions enter the repair. A separate follow-up could isolate compact Stone vertically from its neighbors and replay both orders plus the adjacent control before changing any other fixture.

## Post-merge callback check

I checked the previously untraced rooms in a new disposable checkout of [the landed squash](https://github.com/zekenaulty/Coppermine/commit/7024837e29f91c0f896479ffd817641325f08bbf). The [result and server lines](callbacks.txt) cover all 19 world starts and three island starts in natural order. All 22 passed. A separate test-only probe observed the four-argument Level.setBlock in the test level on the server thread during GameTestInfo.tickInternal, including scheduled test callbacks and sequences. It recorded 1,457,797 unique addresses summed per test, including one test with zero writes. All six earlier coordinate sets matched exactly.

No further pair could touch in these maps. For every nonempty pair involving one of the other 16 tests, the gap between relative X ranges exceeded even seven maximum grid steps plus 15 blocks per side for chunk alignment. The remaining six gave the same two overlapping pairs. This is a check of observed writes on the landed revision. Independent world ticks, writes through other APIs or levels, reads, incidental shared state, and variation across all possible generation seeds remain outside the result.

Use a fresh offline Java 21 disposable checkout of the squash with D pointing to this evidence directory. Apply only the callbacks patch. Its hooks collect coordinates without changing placement, test order, assertions, or chunk ownership. The checker compares the six original maps and screens all other pairs using the recorded X ranges. If a map or bound changes, inspect that case again.

```sh
git apply --check "$D/callbacks.patch"
git apply "$D/callbacks.patch"
bash ./gradlew --offline --no-build-cache --project-cache-dir .gradle/copper-tests \
  -Pcoppermine -PcopperTests runGameTestServer -PgameTests=world_starts,island_starts --console=plain
python3 -B "$D/callbacks.py" runs/coppermine-gametest
```
