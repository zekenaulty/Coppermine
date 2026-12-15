# Omni-Tool appearance review

The slim clockwork appearance is implemented on the existing persistent
`mycraft:omni_tool`. Five earned grades change its chassis; installed functions
and treatments add matching hardware to the hotbar icon and physical model.
See the [design and appearance mapping](../../omni-tool-appearance.md).

## Verified source and build

The final integrated test and ordinary jar build used local source checkpoint
`cebe6c897ca70b04f6a6c52f7d9cc5c99a98e78a`, based on main
`cd5187e41e65deff6d32f22f96b53b6fd760ca7e`. The
[source manifest](tested-sources.sha256) records all 79 changed production,
test and authoring files. Documentation and capture files are excluded from
that manifest so adding this evidence does not change the tested source set.

| Check | Observed result |
| --- | --- |
| Integrated `-Pdemo -PcopperTests runGameTestServer` | All **525 required tests passed**; build successful |
| Ordinary `-Pdemo jar` | Build successful |
| Omni asset generator `--check` | Passed: sixteen reusable presentation parts |
| Metallurgy generator `--check` | Passed |
| Production jar contents | Appearance classes present; all 70 changed resource files match the repository byte for byte |
| Test isolation | All 145 testmod source-class families, including the review helper and appearance GameTests, absent from the ordinary jar |
| Source manifest | All 79 hashes verified |

The final test run includes main's newer nugget/storage-block repair workflow.
It replaces the earlier 524-test result from before that integration. The new
appearance tests cover grade boundaries and mastery caps, installed fittings,
read-only rendering of legacy/JEI stacks, independence from mode and identity,
serialization, worn state and repair preserving the accumulated tool state.

Ordinary artifact: `mycraft-copperline-0.36.1.jar`, **2,505,025 bytes**.
SHA-256:

```text
8f8c0567624cce5aaef2f7d93fb1de639d73102d502161fb7ae788eb45e762be
```

The artifact digest identifies this local build; it is not a claim that Gradle
produces byte-identical archives on other machines. A trimmed
[validation record](validation.txt) includes the run summaries and native state
observations.

## Icon study

This plate composites the actual authored 32px GUI layers at enlarged and normal
GUI scales. It is a diagnostic asset view, **not an in-game screenshot**. The
first row isolates earned-grade changes; the second shows fitted capabilities.
The final row shows the same fittings with different existing core tints.

![Actual Omni-Tool icon layers across grades, fittings and core materials](icon-study.png)

## Native client review

The native Minecraft 1.21.1 / NeoForge 21.1.268 client ran with Create 6.0.10 and
JEI 19.76.1.484. Captures come from the disposable single-player world
`Omni Tool Review`, using the explicitly guarded testmod helper. The helper
supplied valid example XP, cores and fittings for visual inspection. This was
not a natural Survival progression playthrough.

The visual session preceded the final rebase onto main. The appearance code,
models and textures in the screenshots are unchanged by that rebase. Main's
repair implementation was checked for compatibility, then the complete combined
GameTest suite and ordinary jar build were run as recorded above.

### Different tools in both hands

The plain copper tool and a fully fitted, enchanted netherite tool render at the
same time. Their shapes, tint and glint remain independent. The hotbar shows the
supplied progression samples. Resource reloads loaded the same models without
missing Omni-Tool model or texture errors.

![Plain copper main hand and fitted enchanted netherite offhand](both-hands.png)

### Physical model and display contexts

The final third-person transform keeps the head upright and the grip in the
player's hand. The display behind the player includes native item frames and a
dropped tool entity; both use physical geometry. First-person placement was
also checked in both hands.

![Final third-person grip, item frames and dropped-item display](third-person.png)

### Inventory and JEI

The normal `omni-tool` search shows one actual Omni-Tool item. Existing material
and fitting items also match because their tooltips mention the tool. No visual
grade or appearance part is registered as an item, recipe or extra JEI entry.
The nine supplied samples in the inventory/hotbar are different states of that
same registered item.

![Progression samples and normal JEI text search](inventory-and-jei.png)

### Worn state and actual repair

The worn grade-4 netherite example retained its complete fitted assembly at
`2603/2604` wear. Calling the real `OmniTool.repair` with four explicitly supplied
core units restored it to `0/2604` wear and removed only the broken overlay.
Grade, core and all fitted parts remained visible; treatment usage remained
`13/21`. Automated tests additionally verify saved identity, name, experience
and treatments survive repair and serialization.

![Worn tool with broken overlay and native state report](worn.png)

![Repaired tool with the same earned and fitted hardware](repaired.png)

## Reproduction

Run the following with the repository's Java 21/Gradle environment:

```bash
python scripts/art/omni_tool.py --check
python scripts/metallurgy_tooling.py --check
sha256sum -c docs/evidence/omni-tool/tested-sources.sha256
./gradlew -Pdemo -PcopperTests runGameTestServer --console=plain
./gradlew -Pdemo jar --console=plain
```

For a native review, launch the test profile and create a disposable,
commands-enabled single-player world named exactly `Omni Tool Review`. Use
`/omni_review loadout`, `/omni_review display` and `/omni_review status`.
`/omni_review repair` exercises the real repair method on the supplied worn
sample. The helper only runs for the owning player in that exact world and is
excluded from normal builds.
