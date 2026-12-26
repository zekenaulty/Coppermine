# Rebuild villages from saved decisions

[Capability map](README.md) · [Floor plans and access](villages.md) · [Ruin and library rebuilds](encounters.md)

**Design history and build dependencies differ.** At [fc7c0a37](https://github.com/zekenaulty/Coppermine/tree/fc7c0a3786d5832afe7140482720e0cbd153d6a0), the [provider](../../scripts/underworks/provider.py) names Terra and Astra. The saved proposals constrain room use, materials and relationships. Python builds cells, geometry and NBT. Java places the packaged results. A new model response is unnecessary for a rebuild and would change the evidence.

[Use the common authoring command](../content-authoring.md) for new proposals and isolated replays. The original audit findings below refer to the old compiler.

## Start with the shipping inputs

Use the [offline baseline](README.md#offline-baseline) in a clean disposable checkout. Start from the pinned tree for comparison. Rebuild against your target separately. Keep the first pass read-only. The checks below ran with assertions enabled. For intentional changes omit `--check` only on the owning generator, examine the complete diff, rebuild any consumers and rerun checks. The conventional roots are [data](../../coppermine/src/main/resources/data/coppermine) and [assets](../../coppermine/src/main/resources/assets/coppermine).

| Workstream and authority | Reproduce from the root | Downstream contract |
|---|---|---|
| V / L · [Job houses](../village-jobs.md), [jobs](../../scripts/village_jobs.py) and [mill](../../scripts/village_house_mill.py), [crusher](../../scripts/village_house_crusher.py), [press](../../scripts/village_house_press.py) | `python scripts/village_jobs.py --check` passed against the local 21.1.268 client-extra resources JAR. The builder opens vanilla plains houses, asserts replaced cells and sinks the water races. Pin one matching artifact under build. The script takes the first matching filename. | Five `structure/village/jobs` templates, jobs pool, job sites, tags, models and profession outfits. Compare NBT payload, JSON text and decoded pixels. [Job tests](../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageJobGameTests.java) check residents and actual Create output. Rebaseline vanilla assumptions only after reviewing the new layouts. |
| V · [Works quarter](../../scripts/village_works.py) | `python scripts/village_works.py --check` passed. Python plans and shared tags produce works templates, roads, processor, pool, jobs, Ponder copies, dictionary, advancements and test lot. | [Works tests](../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageWorksGameTests.java) exercise professions and production. Keep plans and preview copies together. |
| V · [Industrial district](../../scripts/village_schematics.py) | `python scripts/village_schematics.py --check` passed. Plan definitions produce `structure/village/v1`, Ponder copies and [schematic_dictionary.json](../../coppermine/src/main/resources/data/coppermine/copperline/schematic_dictionary.json). | [VillageSchematics](../../coppermine/src/main/java/dev/zythis/coppermine/VillageSchematics.java) and [industry tests](../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageIndustryGameTests.java) link inspection cells, commissioned buildings and production proofs. Preserve [legacy layouts](../../coppermine/src/testmod/java/dev/zythis/coppermine/VillageLegacyLayoutGameTests.java). |
| V · [Expedition templates](../../scripts/expedition_templates.py) | `python scripts/expedition_templates.py --check` passed. Owns fitter, squares and courts, including vanilla references in homes and workshops. Check [pools](../../coppermine/src/main/resources/data/coppermine/worldgen/template_pool/expedition/v1) individually. | Fitter also enters the Astra workshop inventory. Hand-maintained greens, yards and decor sit beside generated pools. Check [encounters](encounters.md) separately. |
| D · [WorldEdit](../worldedit.md#building-for-villages) and [Proving Ground](../proving-ground.md) | On an authorized disposable plot use `/we template save … --export` and `/we template pool add` or the QA export route. Inspect the [owner metadata](../../coppermine/src/main/java/dev/zythis/coppermine/ProvingGroundTemplates.java), original ID, entrance and palette. | Port script-owned changes to their source. Review hand-owned files, new pool entries and vanilla overrides separately. Round-trip a fresh placement through [ProvingGroundGameTests](../../coppermine/src/testmod/java/dev/zythis/coppermine/ProvingGroundGameTests.java). No player export was inspected. |

## Replay the shipping estate

These commands **write into the checkout**. Use only a throwaway copy. Compare against a clean Git tree, keeping the worktree under review unchanged. [Landfall](../../scripts/landfall.py) uses the expedition template writer and [loot helpers](../../scripts/structure_loot.py). [Astra](../../scripts/village_astra_build.py) reads previously built workshop NBT, [eight batches](../village-studio/astra/README.md#rebuilding-the-edition), landmarks and citadel palettes. [Lanes](../../scripts/village_astra_lanes.py) use the shared lot kit.

```sh
python scripts/landfall.py
python scripts/village_astra.py list
python scripts/village_astra_build.py
python scripts/village_astra_lanes.py
git status --short
```

**V** · Compared a fresh archive replay with the baseline. All 25 Landfall, 43 Astra and seven lane templates matched on decompressed bytes. Five Landfall loot tables, three layout reports and [astra.json](../../coppermine/src/main/resources/data/coppermine/copperline/astra.json) matched. Of the 75 NBT files, **40 differed as gzip files** (15, 18 and seven respectively). Keep wrapper drift separate from payload drift. The following comparison also catches deleted names. Inspect untracked outputs separately.

```sh
python - <<'PY'
import gzip, pathlib, subprocess
root = pathlib.Path("coppermine/src/main/resources/data/coppermine/structure")
for group in ("landfall", "astra", "astra_lane"):
    folder = root / group
    names = subprocess.check_output(["git", "ls-tree", "-r", "--name-only", "HEAD", str(folder)], text=True)
    expected = {pathlib.Path(p) for p in names.splitlines() if p.endswith(".nbt")}
    assert expected and expected == set(folder.rglob("*.nbt"))
    wrappers = 0
    for path in sorted(expected):
        old = subprocess.check_output(["git", "show", "HEAD:" + path.as_posix()])
        new = path.read_bytes()
        assert gzip.decompress(new) == gzip.decompress(old), path
        wrappers += old != new
    print(group, len(expected), wrappers)
PY
```

**Island replay** · [Six saved choices](../village-studio/islands/islands.json) match the [shipping file](../../coppermine/src/main/resources/data/coppermine/copperline/astra_islands.json) consumed by [AstraIsland](../../coppermine/src/main/java/dev/zythis/coppermine/AstraIsland.java). The [exporter](../../scripts/village_astra_islands.py) now requires both the receipt and result and checks the prior network. The [ordered queue](../../scripts/village_astra.py) checks decisions and receipts offline, including the last batch. Missing evidence stops replay. No key is needed.

## Review worlds and historical controls

Run each command separately under the same interpreter, choosing an unused output directory. Review ZIPs feed [village-pilot.gradle](../../gradle/village-pilot.gradle) or the [Astra overlay](../../gradle/astra-review.gradle). The latter also supports the isolated survey profile. Keep these rehearsals separate from ordinary distribution.

| Design lineage | Offline command | V · Result and remaining work |
|---|---|---|
| [Pilot Street](../village-studio/README.md) · one documented Terra proposal, [renovation compiler](../../scripts/village_studio.py) | `python scripts/village_studio.py build docs/village-studio/pilot.json .local/street` | The original three decompressed hashes still match the pre-rename sources. [Reviewed mappings](../../scripts/village_parents.json) allow the current edition as a unit. [Regressions](../../scripts/village_preservation_test.py) exercise protected cells, machine approaches, historical tags and wrong parents alongside [landing tests](../../scripts/village_studio_test.py). |
| [Four Ages](../village-studio/four-ages.md) · documented Terra proposal, [landmarks](../../scripts/village_landmarks.py) | `python scripts/village_landmarks.py build docs/village-studio/landmarks.json .local/district` | 16 NBT entries in landmarks.zip. Inspect transitions and walk the stair from both ends. |
| [Three Wards](../village-studio/three-wards.md) · [citadel](../../scripts/village_citadel.py) offers Terra proposals | `python scripts/village_citadel.py build docs/village-studio/citadel.json .local/wards` | 171 NBT in citadel.zip. Check circuits, sockets and wall joins. A provider call in source alone gives no receipt for a particular plan. |
| [Fort towns](../village-studio/fort-towns.md) · documented Astra proposal, [town kit](../../scripts/village_towns.py) | `python scripts/village_towns.py build .local/town3` | 75 NBT in towns.zip from towns.json and shared kits. The [standalone checker](../../scripts/village_towns_test.py) verified all 12 stages. Use the [gallery](../../scripts/village_towns_gallery.py) with that directory. Check actual mill output in the review profile. |
| [Second pass](../village-studio/islands/README.md#repeat-the-second-pass-offline) · [offline reviser](../../scripts/village_astra_revise.py) | `python scripts/village_astra_revise.py --plans docs/village-studio/revision-2 --out .local/edition2` | The original, renamed and [stair-repaired](../evidence/stairs-606/README.md) editions are checked as whole sets. Match decompressed input fingerprints before reconstructing the archived request with its original compressed byte hashes. Run `python scripts/village_astra_revision_test.py .local/edition2` to check 40 revised structures. Keep this overlay separate from shipping. |

**Control for [#383](https://github.com/zekenaulty/Coppermine/pull/383).** Use a clean folder and the [original parent tree](https://github.com/zekenaulty/Coppermine/tree/68d31b803f7d89f21439dd004be78c7447443988). Only the historical **data** is needed. Keep it out of the active resource tree. Never change the request receipts to force acceptance.

```sh
mkdir -p .local/old-605
git archive 68d31b803f7d89f21439dd004be78c7447443988 demo/src/main/resources/data/mycraft | tar -x -C .local/old-605
parent=.local/old-605/demo/src/main/resources/data/mycraft
python scripts/village_preservation_test.py --historical "$parent"
python scripts/village_astra_revise.py --parent "$parent" --plans docs/village-studio/revision-2 --out .local/old-candidate
python scripts/village_astra_revision_test.py --parent "$parent" .local/old-candidate
```

The [parent replay lesson](../../.agents/learning/records/replay-structure-parent-before-rebaseline.json) explains why a safe migration preserves historical identities, verifies old and new payloads separately and records how reviewed namespace or palette changes map between them. Test a changed protected cell and a wrong parent as rejection controls. Apply the same distinction to [room identifiers](encounters.md#library-migration-evidence).
