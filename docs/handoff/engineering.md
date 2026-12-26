# Keeping Create: Coppermine running

The shipping game uses the [Coppermine profile](../../coppermine/pack.json) and custom mod **Coppermine**. Its in-world freight network is **The Copperline**. See the [fresh install and rollback guide](../coppermine-migration.md) before changing a live installation.

For generator ownership, known baseline failures and [Minecraft and NeoForge upgrade checks](../capabilities/README.md#rehearse-a-minecraft-and-neoforge-upgrade), start at the [capability map](../capabilities/README.md).

## Verify a pull request

[Content authoring](../content-authoring.md) covers direct agent proposals, replay, approval boundaries and pinned verification. The PR job reuses the client artifacts from Gradle, installs hash-checked wheels into a dedicated Python 3.12 environment and runs [the offline gate](../../scripts/verify_authoring.py). Missing caches, skipped suites and changed catalogs require investigation. Preserve the raw parent before changing any digest.


The Coppermine GameTests workflow runs on pull requests, pushes to main and manual dispatch.
Use Java 21, the pinned Gradle wrapper and Python. The Coppermine build verifies the locked mod downloads
and compiles quests before running the headless server. Keep the full run unfiltered.
The pipeline checks the Gradle exit status and runs `python scripts/check_gametest_log.py gametest-ci.log`
on the captured log. All current tests are required. Started, completed and passed counts must agree
and meet the reviewed floor in the checker. Compare the count with the last green main run before merging.
Check the [expected batch minima](../../scripts/fixtures/gametest_batches.json) and [production report](../../scripts/production_benchmark.py) even when totals agree. If tests are retired, moved or made optional, explain the change and update both the reviewed names and floor in the same PR. Record expected scenario changes with a complete benchmark log.

Download `coppermine-gametest-logs` from the run for the raw log, server logs and any crash reports.
A green run does not verify client rendering or controls. Follow the [playtest procedure](../../.agents/skills/copperline-playtest/SKILL.md)
for those checks.

## Identify the build and the world

| What | Where | What to check |
| --- | --- | --- |
| Everyday launcher | [Play Coppermine.cmd](../../Play%20Coppermine.cmd) | Launches NeoForge with a fixed copy of the release JAR. The direct development profile reads mutable build outputs. Check for an active client first. |
| Local client | `runs/coppermine-client/` | Check the active instance before using `saves/`. Use a new world when switching to 0.41.0. |
| Dedicated development server | `runs/coppermine-server/` | Check `level-name` in the active `server.properties`. [Set industrial difficulty](../industrial-difficulty.md#fresh-dedicated-server-or-reset) on that save before first login. |
| Launcher import | `dist/create-coppermine-0.41.0.zip` | The manifest references 22 mod files and two shader packs. Overrides include `coppermine-0.41.0.jar` and the generated quest book. |

**0.41.0 requires fresh worlds.** Stop both sides and back up any installation you need to keep, including its entire save directory. The game uses only the new Coppermine directories. Leave earlier saves, server configs and overrides with the old build. To roll back, return to that original installation. **`-PcopperTests runClient` shares the normal client directory.** Use a separate instance for client reproductions.

The active profile stages quest overrides using `.coppermine-override-hashes.json` and keeps divergent quest files in `.coppermine-quest-backups/`. For server tuning see [coppermine-server.toml](../mining-profiles.md). The [industrial mode](../industrial-difficulty.md) and its history live in each new world’s `coppermine-industrial.json`.

## Build and release

Use Java 21, Python 3.11+, curl and the Gradle wrapper from the repository root. The [base lock](../../pack.lock.json) pins Minecraft 1.21.1 and NeoForge 21.1.268. Its 0.2.0 label belongs to the legacy pilot. Keep [coppermine/pack.json](../../coppermine/pack.json) and the mod’s [loader metadata](../../coppermine/src/main/resources/META-INF/neoforge.mods.toml) in step for the shipping release.

From PowerShell, choose the relevant entry points. CI runs the unfiltered headless suite.

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Java\jdk-21"
py -3 scripts/quests.py build
py -3 scripts/quests.py check
.\gradlew.bat -Pcoppermine -PcopperTests runGameTestServer --console=plain
py -3 scripts/guidance.py build --profile coppermine
```

GameTests use `runs/coppermine-gametest` and `build/copper-tests`. A manual QA server uses `.\gradlew.bat -Pcoppermine -PcopperTests runServer` and `runs/coppermine-qa-server`. Ordinary development servers use `.\gradlew.bat -Pcoppermine runServer`. Keep offline development identities on loopback. Type `stop` for an orderly shutdown.

The release helper uses `build/copper-release`. To check the resulting ZIP and a freshly generated trial map, point `--eula-file` at the operator’s already accepted [Minecraft EULA](https://www.minecraft.net/eula) file. The export helper opens a fresh loopback `runs/export-*` instance, checks manifest pins and packaged resources, starts the server from the shipped JAR, checks FTB quest counts and shuts down.

```powershell
py -3 scripts/check_demo_export.py --eula-file runs/coppermine-qa-server/eula.txt
py -3 scripts/skyblock_trial.py build --pack dist/create-coppermine-0.41.0.zip --world dist/last-siding-0.41.0.zip --eula-file runs/coppermine-qa-server/eula.txt
py -3 scripts/skyblock_trial.py test --pack dist/create-coppermine-0.41.0.zip --world dist/last-siding-0.41.0.zip --eula-file runs/coppermine-qa-server/eula.txt
```

Choose an unused archive name for the [island script](../../scripts/skyblock_trial.py). Never reuse a map from the old namespace. Bare `runClient` opens the clean MDK and `-Pguidance` opens the older quest pilot.

## Where a change belongs

The [runtime sources](../../coppermine/src/main/java/dev/zythis/coppermine) use the registry namespace `coppermine`. [Copperline.java](../../coppermine/src/main/java/dev/zythis/coppermine/Copperline.java) wires content and player events. Some commands use NeoForge event subscribers and register outside this class. [GameTests](../../coppermine/src/testmod/java/dev/zythis/coppermine) live in a separate source tree which the release build excludes.

| Work area | Start here | What to protect |
| --- | --- | --- |
| Project Table and kiln | `ProjectTableEntity`, `CountedTableDrawer`, `ProjectCraftPayment`, `ProjectAutoCraft`, `PackedWorkshop`, `IntegratedKilnEntity`, `KilnItemPort`, `MachineItemSides` | Test simulated extraction, real transfer, blocked inventory and breaking/replacing the block. Check that a paid craft, pinned recipe, side settings and stored items survive the round trip exactly once. [Table transaction details](../evidence/automatic-craft-transaction.md) |
| Refinery and hydraulics | `DryRefinerEntity`, `MillingColumnEntity`, `RollCrusherEntity`, `QuarryRefineryEntity`, `SiftingRecipe`, `CompactWaterMillEntity`, `HydraulicWashingChamberEntity`, `ThermalExchangeEntity` | Check the bottom outlet with an actual hopper after changing grade mid-batch. Previous mixed stock must remain retrievable. Check recipes, stress, signs of rotation, fluid and backpressure on the pinned Create release. [Mesh and outlet evidence](../evidence/refinery-meshes/README.md) |
| Mining, shop and early hand actions | `MiningSkill`, `MiningShop`, `HandSifting`, `mixin/MiningPistonMixin` | Exercise both hands, Ultimine's real connected harvest, re-placed stone, and a purchase across an XP-level boundary. Tests are `HandSiftingGameTests`, `MiningTradeGameTests`, `MiningShopGameTests`, and `MiningUltimineGameTests`. [Rates and prices](../mining.md) |
| Freight, travel and player guidance | `StationEndpoint`, `FreightStationEntity`, `PassengerService`, `Journal`, `IntegrationPlan` and [authored chapters](../../coppermine/content/chapters) | Separate crew quest completion from each player's native proof. Use a real shipment or processing event when a quest claims one. Check pinning, loaded destinations, inventory room and ownership. [Authoring procedure](../authoring.md) |
| Recipes and client behavior | [Pack recipes](../../coppermine/src/main/resources/data/coppermine/recipe), [Create namespace overrides](../../coppermine/src/main/resources/data/create/recipe), [JEI](../../coppermine/src/main/java/dev/zythis/coppermine/compat), [screens](../../coppermine/src/main/java/dev/zythis/coppermine/client), [mixins](../../coppermine/src/main/java/dev/zythis/coppermine/mixin) | A recipe collision can change what is actually processed. Compare loaded recipes with both JEI and a real machine. Screen layout, wheel gestures, container buttons and click behavior need a real client check. |

The [shipping mod lock](../../coppermine/mods.lock.json) supplies filenames, source links, SHA-256 and exact versions. See the [installed mod list](../installed-mods.md) for bundled libraries. Extra JARs in `.local/mod-cache/coppermine` are excluded unless named in the lock. The [profile wiring](../../gradle/guidance.gradle) selects compile APIs and runtime jars and stages the quest files. Gradle's `--offline` uses its cache; the separate sync helper can still fetch missing pinned mod files.

## Triage from what the player saw

* **A quest changed back or disappeared.** Compare the approved JSON, its native advancement and the generated SNBT and journal. Run the quest compiler and `check`. The launcher backs up divergent in-game FTB files under the instance's `.coppermine-quest-backups` before staging approved content. `-PkeepQuestEdits` helps reconcile an intentional editor change. Keep published quest identifiers stable so existing progress still resolves.
* **The play session behaves differently from the suite.** Check the actual instance, runtime version and recipe load errors in its `logs/latest.log`. Use a copy to reproduce the exact stack, face, tool, previous order and extraction path. For a hand action, include the offhand fallback and cooldown. A server fixture calling one item method will miss a client's second interaction.
* **A test fails, then unrelated item drops vanish.** Read the *first* exception. In the initial 0.25.0 Ultimine fixture, sending a shape/cooldown packet through a player with no channel interrupted FTB's batch and poisoned later tests in that JVM. The final test supplies an in-memory endpoint for HUD packets and runs the real harvest. A separate [FTB codec diagnostic](../evidence/ftb-gametest-bootstrap.md) explains the GameTest-only serial initialization setting. Ordinary gameplay configs were left unchanged.
* **Crash or unexpected item loss.** Capture the exact reproduction, version, stack and instance log/crash report. Keep before and after copies of the affected world if the player can provide them. Use a disposable copy for commands, survival reruns and rollback checks. A ZIP built from source cannot recover a player's table inventory.

## Historical 0.25.0 evidence

The local suite log (`.local/mining-025/tests-final.log`) records **182 required tests passed**. The imported server log (`.local/mining-025/export.log`) verifies the 0.25.0 archive booted with **7 chapters and 61 quests**. The Python authoring suite passed 17 tests during the release. [Earlier real-client and dedicated evidence](../evidence) is dated per feature. The [island report](../skyblock-trial.md) records a separate survival copy through the first hand-cranked Millstone, and distinguishes the supplied-Eyes portal check from the unaided opening. There is no complete timed 0.25.0 survival run through the End. The mining-rate estimate is a simulation. For a new claim about feel or elapsed playtime, record the starting items, actual player actions and observed time on a fresh copy.
