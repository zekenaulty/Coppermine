# From a floor plan to a playable vault

[Capability map](README.md) · [Underworks skill](../../.agents/skills/copperline-underworks/SKILL.md) · [All 16 encounters](../gameplay-audit/encounters.md#all-16-scripted-encounters)

At [fc7c0a37](https://github.com/zekenaulty/Coppermine/tree/fc7c0a3786d5832afe7140482720e0cbd153d6a0), **the expedition rebuild matches and the room library check fails**. All eight library rooms still compile to the shipped bytes. Their catalog carries earlier hashes. Keep the published names until the migration is reconciled.

## Reproduce offline

Run separately from the root using [studio dependencies](../../scripts/underworks/requirements.txt). V here covers CPython 3.12.14, nbtlib 2.0.4, jsonschema 4.26.0 and Pillow 13.0.0. Choose a new output directory for each draft. No key, model or Minecraft installation is involved.

```sh
python scripts/expedition_templates.py --check
python scripts/dungeon_studio.py build docs/dungeon-studio/last-shift-bellworks.json --out .local/rooms/bellworks-605
python scripts/dungeon_library.py check
```

| Workstream | Inputs, products and limits |
| --- | --- |
| V · [Expeditions](../../scripts/expedition_templates.py) · [#273](https://github.com/zekenaulty/Coppermine/issues/273) | `Every file matches.` The builder compares decompressed NBT, JSON values and RGBA pixels, including the fitter's profession art. Without `--check` it writes changed outputs. [Six encounter definitions](../../coppermine/content/dungeons) feed three ruins, two [fight halls](../../scripts/dungeon_arenas.py) and one [piston gallery](../../scripts/dungeon_puzzle.py). Edit the builder and anchors together. Run [structure_loot.py](../../scripts/structure_loot.py) in the disposable tree when changing loot tables or chest locations. It writes tables and patches templates. Then rerun the expedition check. |
| V · [Room studio](../../scripts/dungeon_studio.py) · [#108](https://github.com/zekenaulty/Coppermine/pull/108) | [Bellworks](../dungeon-studio/last-shift-bellworks.json) produced `last_shift_bellworks_fe45433b`, 11 bays, 14 openings and four guard posts. Inspect `blueprint.json`, `encounter.json`, `room.nbt`, `checks.json`, `preview.html` and the review ZIP. Native rehearsal remains pending. |
| D · [Design provenance](../dungeon-studio/README.md) | The studio records one Terra response to the [brief](../dungeon-studio/brief.txt) and attributes eight shipped rooms to Terra. [Provider](../../scripts/underworks/provider.py) supports Astra too. That option alone establishes no authorship. `prompt` exports a schema for another author. Save a reviewed design, then use `build`. Both studio and library `generate` spend money and require separate approval. |
| D · [Studio checks](../../scripts/underworks/proof.py) | [Closed vocabulary](../../scripts/underworks/contract.py) → [physical compiler](../../scripts/underworks/build.py) → flat dry-floor flood before and after opening, control approaches, guard clearance, gate, outlet and compass slit. [Corruption tests](../../scripts/dungeon_studio_test.py) exercise these constraints. The three raised ruins bypass this compiler. Its two-air-cell proof cannot certify stairs or live targeting. |
| L · [Native trial](../dungeon-studio/README.md#run-a-native-trial) | Feed the ZIP to [studio Gradle setup](../../gradle/dungeon-studio.gradle) with `-PstudioPack`, require the `studio_draft` batch and full summary. In an authorized disposable world use [Proving Ground](../proving-ground.md#review-an-underworks-court) for owner edits and rehearsal. Port the export back to the generator. Native trials reposition actors. A walkthrough remains separate. |

## Library migration evidence

V · [Library checker](../../scripts/dungeon_library.py) exits 1 at `maras_dark_seed_363c60eb`. Separate a bad build from stale metadata for **every** [blueprint](../../coppermine/content/underworks) with this read-only probe.

```sh
PYTHONPATH=scripts python - <<'PY'
import gzip
from hashlib import sha256
from dungeon_library import MANIFEST, PLANS, STRUCTURES, compile_room, load
for entry in load(MANIFEST):
    name = entry["name"]
    room, _, _ = compile_room(load(PLANS / (name + ".json")))
    shipped = gzip.decompress((STRUCTURES / (name + ".nbt")).read_bytes())
    digest = sha256(shipped).hexdigest()
    print(name, room.encode() == shipped, digest[:8], digest == entry["sha256"])
PY
```

All eight print `True` for the bytes and `False` for the digest. The first current prefix is `b1ec2ec9`. The [catalog](../../coppermine/src/main/resources/data/coppermine/underworks_library/v1/rooms.json) equals the [pre-#383 catalog](https://github.com/zekenaulty/Coppermine/blob/68d31b803f7d89f21439dd004be78c7447443988/demo/src/main/resources/data/mycraft/underworks_library/v1/rooms.json). Each recorded digest matched its old decompressed NBT. As a control, changing only the namespace from `coppermine:` back to `mycraft:` in palette names, seal ID and embedded schematic **in memory** and re-encoding recovered all eight old hashes and the historical Bellworks prefix `0c506725`. See the [namespace migration](https://github.com/zekenaulty/Coppermine/pull/383).

D · [DungeonLibrary](../../coppermine/src/main/java/dev/zythis/coppermine/DungeonLibrary.java) reads names, titles and resource existence. [Court history](../../coppermine/src/main/java/dev/zythis/coppermine/DungeonCourtHistory.java) depends on ordered catalog prefixes, including partially generated cells. The Python checker also derives each filename suffix from the digest. Changing just the hash field would still fail. This evidence establishes a tooling fault. A runtime load failure is unproven.

**Before another admission** have the [#114](https://github.com/zekenaulty/Coppermine/pull/114) library maintainer separate stable IDs from current payload digests, document the historical suffixes, compare order and identities against the base revision, and reject unreviewed byte drift. Cover migration, corrupted bytes, removal and reordering alongside [saved-cell tests](../../coppermine/src/testmod/java/dev/zythis/coppermine/DungeonCourtHistoryGameTests.java). Gate CI on all eight and the draft fixture. Revisit NBT `DataVersion=3955` and draft data pack format 48 together on upgrade.

**Publication hazard** · `admit` writes into the checkout before validating. `publish` and `generate --publish` can push, open an unsigned PR and attempt a merge after focused trials without waiting for the full CI and review cycle. Keep those operations out of verification. Separate admission in an isolated branch from [signed review and authorized merge](../../.agents/skills/copperline-issue-flow/SKILL.md).

## Walk Tide Pump from source to reward

1. **V · Decode the emitted room.** [Builder](../../scripts/expedition_templates.py) embeds the [schema-1 definition](../../coppermine/content/dungeons/tide_pump.json) as `Schematic` at the north-facing seal (35,3,14). The [shipped NBT](../../coppermine/src/main/resources/data/coppermine/structure/expedition/v1/tide_pump.nbt) measured 41 × 13 × 31, with 6,253 block entries, SHA-256 prefixes `e57db34da8fc` for the file and `afe0673822ac` for decompressed NBT and exact JSON agreement. [Loot injection](../../scripts/structure_loot.py) adds workroom (12,1,1), gallery (14,1,28) and hidden cache (24,1,25) chests independently of the seal.
2. **D · Find the consumer.** [Survey sites](../../coppermine/src/main/java/dev/zythis/coppermine/SurveyStructure.java) draw the ruin from [three home candidates](../../coppermine/src/main/resources/data/coppermine/worldgen/template_pool/expedition/v1/dungeons.json). [DungeonGenerator](../../coppermine/src/main/java/dev/zythis/coppermine/DungeonGenerator.java) also reaches it through [six standard courts](../../coppermine/src/main/resources/data/coppermine/worldgen/template_pool/expedition/v1/underworks_courts.json) when the library does not supply the room. A compass bearing alone cannot select Tide Pump.
3. **V · Inspect the approach.** At Z=14 walk east through the trigger at (5,1,14). Bridge stairs rise at X=9 and 17 and descend at 13 and 21. At X=26 and 27 the last two steps climb to the deck at feet Y=3. Only 18 of 126 stair blocks occupy these low runs across Z=13–15. The centerline has two air cells above the treads. Nine north–south bars fill X=33, Y=3–5, Z=13–15. This is a static section, with no live traversal claim.
4. **D · Resolve the placed shape.** [#573](https://github.com/zekenaulty/Coppermine/issues/573) and [#575](https://github.com/zekenaulty/Coppermine/pull/575) join fences, panes and bars via [template loading](../../coppermine/src/main/java/dev/zythis/coppermine/mixin/TemplateConnectionsMixin.java) and [post-placement seams](../../coppermine/src/main/java/dev/zythis/coppermine/BlockConnections.java). These bars already carry both connections in NBT. Preserve them. Neither the side flags nor visible holes prove a ray can reach the seal. Recheck the mixin target, chunk seams and native shapes after upgrades.
5. **D · Solve and observe.** [SurveySignals](../../coppermine/src/main/java/dev/zythis/coppermine/SurveySignals.java) validates the graph. [Vault entity](../../coppermine/src/main/java/dev/zythis/coppermine/SurveyVaultEntity.java) rotates offsets with the seal and samples every five ticks. Power both levers at (16,2,3) and (17,2,25) to latch `primed` and light (33,6,14). Normal play requires two waves totaling three husks and one skeleton. At the audited revision Peaceful requires an accepted [compass](../../coppermine/src/main/java/dev/zythis/coppermine/SurveyCompass.java) at the solved seal.
6. **D · Separate victory, claim and guidance.** Victory clears gate bars once and powers (38,4,19). [Shared ledger and release](../../coppermine/src/main/java/dev/zythis/coppermine/SurveyVault.java) replace the seal once with a barrel using [survey loot](../../coppermine/src/main/resources/data/coppermine/loot_table/chests/survey_vault.json). Check one share per opener with Lootr and one shared roll without. [Personal witnesses](../../coppermine/src/main/java/dev/zythis/coppermine/DungeonProgress.java) feed [chapter and journal](../../coppermine/content/chapters/09-underworks.json). Compare actual card, journal, signs, “shared contents” message and [guide](../expedition-settlements.md#at-a-ruin) against the active loot mode.
7. **D / ? · Check the view.** The [blockstate](../../coppermine/src/main/resources/assets/coppermine/blockstates/survey_vault.json) maps to a [model](../../coppermine/src/main/resources/assets/coppermine/models/block/survey_vault.json) using vanilla chiseled copper, vault top and cut copper. Inspect those sprites, connected bars, lamps, stair faces and vanilla guard appearances in the loaded pack. [Custom hostile coverage](../gameplay-audit/visual-requirements.md) addresses different actors. Active pack appearance remains unknown here.

To repeat the geometry check, run this from the root with the same interpreter.

```sh
python - <<'PY'
from pathlib import Path
import gzip, hashlib, json, nbtlib
p = Path("coppermine/src/main/resources/data/coppermine/structure/expedition/v1/tide_pump.nbt")
raw = p.read_bytes()
print(hashlib.sha256(raw).hexdigest(), hashlib.sha256(gzip.decompress(raw)).hexdigest())
t = nbtlib.load(p)
for block in t["blocks"]:
    x, y, z = map(int, block["pos"])
    state = t["palette"][block["state"]]
    tag = block.get("nbt", {})
    if "Schematic" in tag:
        assert json.loads(str(tag["Schematic"])) == json.loads(Path("coppermine/content/dungeons/tide_pump.json").read_text())
    if z == 14 and y <= 6 or "LootTable" in tag or state["Name"].endswith("_stairs"):
        print((x, y, z), state, tag.get("LootTable", ""))
PY
```

## Acceptance boundary

**Every rebuild** · Keep [connection](../../coppermine/src/testmod/java/dev/zythis/coppermine/BlockConnectionGameTests.java), [rotated vault](../../coppermine/src/testmod/java/dev/zythis/coppermine/ExplorationSettlementGameTests.java), [circuit and roster](../../coppermine/src/testmod/java/dev/zythis/coppermine/SurveyTrialGameTests.java) and [loot](../../coppermine/src/testmod/java/dev/zythis/coppermine/LootrStructureGameTests.java) tests. The interaction helper moves an actor to find a ray. Require a stance reachable from the entry through the actual collision shapes with a legal use ray, intact gate and a return path in every rotation. Include unsolved, solved, combat, reload and second-use controls. Track the three Peaceful repairs with [Steward #604](https://github.com/zekenaulty/Coppermine/pull/604).

**Live QA** · [#602 McBotty fixture](../evidence/noticeboard-258/README.md#tide-pump) on `faf8c90b` placed one unrotated room and powered both levers by command. From the same Survival stance the [intact view](../evidence/noticeboard-258/intact.png) targeted bars. Removing one by command exposed the [seal](../evidence/noticeboard-258/sightline.png) and the next use [released a Lootr barrel](../evidence/noticeboard-258/release.png), left unopened. Recheck in naturally placed fresh rooms with unaided controls, both directions, lighting, two actual openers and a restart. Record assisted setup separately. No new client run, save migration or reward judgment here.
