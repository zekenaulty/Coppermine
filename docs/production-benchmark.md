# Production benchmark

A repeatable answer to "what does an hour at the Cobbleforge give on Expert?" (#395). The benchmark runs the real
production code for one hour of game time (72,000 ticks) and compares the result with a checked-in baseline, so a
change that moves production shows up in CI.

## What it measures

Every scenario starts fresh: a new forge, a fresh tool, a fresh player or companion with no practice. Storage is free,
repairs are adequate and nobody travels. Results are per hour.

| Scenario | Who works | Cadence |
|---|---|---|
| `forge_hand_stone_hammer_reference` | A player with a Stone Hammer, replaced when it breaks | The reference 30 strokes a minute |
| `forge_hand_stone_hammer_held` | The same | Held attack, at the hammer's real break speed |
| `forge_hand_copper_omni_held` | A player with a plain copper Omni-Tool, mended when worn | Held attack, at the tool's real speed as it grows |
| `forge_companion_copper_omni` | One linked companion with a fresh copper Omni-Tool, default talent auto-buy, a rank 1 operator | The companion's own work loop, tick by tick |

**Held attack** follows vanilla's client loop. The break takes `ceil(1 / progress)` ticks, counted in floats as the
client counts them. Then five ticks pass before the next start, plus one to restart on the same face. A face that breaks
in one tick is broken every tick. A calibration test confirms the server accepts a stroke at exactly that break time.

Each report lists:
- **Forge output:** what the forge paid on its own schedule (cobblestone or hammered gravel, bonus gravel, bonus sand,
  screening sand).
- **Pocket finds,** by item, kept apart from the forge's output. A *converted* section adds ingots from nuggets, nine to
  one, for reference only.
- **Practice and rank:** player Mining practice and rank, or the companion's Mining experience, level and talents.
- **XP:** the forge's XP, then any Mining XP. A companion's owner must gain neither.
- **Costs:** hammers used, Omni-Tool repairs and the core material they took.
- **Stoppages:** refused strokes, and the companion's ticks in each work status.
- **Setup:** profile rules, seed and revision.

## Rules and randomness

**Profile.** The GameTest server always runs Normal. During a benchmark, a test-only mixin applies Expert's progression
rules: mining pockets, operator caps and proofs. Recipes stay as the server loaded them, and none of these scenarios uses
a recipe.

**Exact, near and seeded values.**
- Each scenario runs twice with different seeds. Values marked exact must agree between the two runs, or the test fails.
- Near values follow from a fixed process but move a little with random draws. A held Omni-Tool is the example: its
  growth draws fractional XP at random, so its stroke count and everything counted from strokes shift by a few. Both
  runs must agree within one percent (at least one), and the baseline allows the same band.
- Seeded values are random rewards drawn from a fixed seed. Every run seeds the player's or companion's random and the
  level's random first, so a run always reproduces itself, and a seeded value never fails by chance.
- **Tolerance.** A seeded value may still move when code changes the order of random draws. A count may move by four
  standard deviations of a Poisson count, `ceil(4 * sqrt(value))`. A level, rank or talent rank may move by one. A real
  rate change is far larger: a quarter more pockets on 800 is 200, and the band is 114.

**Invariants.** The tests also fail on:
- forbidden rewards: a Stone Hammer finding pockets or earning Mining practice, a companion's owner gaining XP or Mining
  practice, or a find the operator's rules don't allow;
- lost or duplicated forge output: the forge's own products must equal its schedule exactly, cut for cut.

## Running it

CI runs the benchmark with every other GameTest. For a focused run, and the report:

```
./gradlew -Pcoppermine -PcopperTests runGameTestServer -PgameTests=benchmark
python scripts/production_benchmark.py report runs/coppermine-gametest/logs/latest.log
```

The report works on a CI log too: `gh run view RUN --log > ci.log`.

**Rebaselining** is deliberate: `python scripts/production_benchmark.py rebaseline LOG` rewrites
`coppermine/src/testmod/resources/benchmarks/production-baseline.json`. Explain the change in the pull request.

**Rerun and review the baseline after changes to:**
- Cobbleforge payouts, Stone Hammer conversion or forge drop handling;
- Omni-Tool speed, wear, repair, experience or mastery;
- companion work, rounds, storage, recovery or talent auto-buy;
- mining pockets, ranks, proofs, operator caps or Expert defaults;
- player break speed, Mining practice or pocket XP.

Track a meaningful regression as its own issue.

## Not yet covered

- The Quarry Full line at 32 to 256 RPM, with and without meshes (slice 2).
- A worker feeding a Quarry, rank 5 operators and late-game proofs (slice 3).
- Profiles other than Expert.
