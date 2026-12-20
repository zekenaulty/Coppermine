# Keeping Copperline running

Workstation handoff, December 7, 2026. The playable profile is **Copperline 0.25.0**. Start PowerShell in `C:\Users\Zythis\Documents\ChatGPT\MC Modpack`. The player can keep using their current session while you edit source, run the isolated server tests, or build a release. A running client picks up Java changes on its next launch.

## Verify a pull request

The Copperline GameTests workflow runs on pull requests, pushes to main and manual dispatch.
Use Java 21, the pinned Gradle wrapper and Python. The demo build verifies the locked mod downloads
and compiles quests before running the headless server. Keep the full run unfiltered.
The pipeline checks the Gradle exit status and runs `python scripts/check_gametest_log.py gametest-ci.log`
on the captured log. All current tests are required. Started, completed and passed counts must agree
and meet the reviewed floor in the checker. Compare the count with the last green main run before merging.
If tests are retired or made optional, review the count and update the checker in the same PR.

Download `copperline-gametest-logs` from the run for the raw log, server logs and any crash reports.
A green run does not verify client rendering or controls. Follow the [playtest procedure](../../.agents/skills/copperline-playtest/SKILL.md)
for those checks. Wait for the intermittent failures in #275 to stabilize before requiring the
`gametest` check in branch protection.

## Identify the build and the world

| What | Where | Why it matters |
| --- | --- | --- |
| Everyday launcher | [Play Copperline.cmd](../../Play%20Copperline.cmd) | Builds the release jar and launches NeoForge with that immutable copy in the usual demo game directory. The direct development profile reads mutable build outputs. When asked to launch, first check whether that client is already running. |
| Player saves | `runs/demo-client/saves/` | The folder called `Copperline - The Last Siding` is the player's working island. Other existing folders include `Copperline - First Departure`, `The Quarry Works`, `The Quarry Works - Compact Crusher`, and `Copperline QA Workshop`. A name alone does not make a save expendable. |
| Launcher import | [mycraft-demo-0.25.0.zip](../../dist/mycraft-demo-0.25.0.zip) | CurseForge manifest, overrides and the Copperline runtime. A launcher resolves the eleven external mods. SHA-256 `9aa841ca3db31ebe02ad6f6db12ad4c11523c7fa1c0933f8f42fb65eb5717bde`. |
| Fresh island | [Copperline-The-Last-Siding-Void-Trial.zip](../../dist/Copperline-The-Last-Siding-Void-Trial.zip) | Separate, unplayed map. Extract into an empty saves directory or under an unused folder name. The world folder contains `level.dat` directly. SHA-256 `341f27b1294a9597b7f2b3f7c11911c2e0a2178089866ceded91601269189791`. |
| Source custody | Current workspace, including untracked files | At handoff `git ls-files` returned zero files. Git showed an unborn `main` and no remote. A clone, worktree, or `git archive HEAD` cannot reconstruct this baseline. Recheck custody before changing branches or cleaning files. |

For an upgrade or world-level diagnosis, let the player save and quit before copying their **whole world directory** to a new location. Opening and repairing a copy leaves advances, FTB team records, machine state, player inventory and the original world together. Never unpack the fresh island over the played folder. For a client reproduction, import the pack into a separate instance or use a separately named copy. **`-PcopperTests runClient` still uses `runs/demo-client`.** That flag isolates GameTest and QA server directories and changes the source set. It does not isolate the client instance.

## Build and release

The [base lock](../../pack.lock.json) pins Minecraft 1.21.1, NeoForge 21.1.268 and Java 21. Its `0.2.0` label belongs to the base profile. The demo follows [demo/pack.json](../../demo/pack.json) and the mod's [loader metadata](../../demo/src/main/resources/META-INF/neoforge.mods.toml). Keep those demo versions in step. [build.gradle](../../build.gradle) pins ModDevGradle 2.0.141. The wrapper pins Gradle 9.2.0. On this workstation the launcher uses `%ProgramFiles%\Java\jdk-21`. Fresh setup needs Python 3.11+ and curl; cached iteration uses the wrapper and `py -3`.

From the workspace root, these commands are independent entry points. Run the ones appropriate to the change.

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Java\jdk-21"
py -3 scripts/quests.py build
py -3 scripts/quests.py check
py -3 -m unittest discover -s scripts -p '*test.py'
.\gradlew.bat -Pdemo -PcopperTests runGameTestServer --offline --console=plain
py -3 scripts/guidance.py build --profile demo
py -3 scripts/check_demo_export.py --eula-file runs/demo-qa-server/eula.txt
```

The GameTest runs in `runs/demo-gametest` and writes to `build/copper-tests`. The release helper uses `build/copper-release` and writes a versioned ZIP under `dist`. The final command opens a fresh loopback `runs/export-*` instance, checks manifest pins and packaged resources, starts a server from the shipped JAR, checks FTB quest counts, then shuts down. The EULA argument references the already accepted local test-server file. For a manual QA server use `.\gradlew.bat -Pdemo -PcopperTests runServer` (`runs/demo-qa-server`). `-Pdemo runServer` uses `runs/demo-server`. Use `stop` for an orderly dedicated-server shutdown. The offline dev identity belongs on loopback.

To recheck an island change with the installed 0.25.0 pack, use the disposable map harness. It checks starter goods, native harvests, repeated generator yield, End frames and Nether fortress availability.

```powershell
py -3 scripts/skyblock_trial.py test --pack dist/mycraft-demo-0.25.0.zip --world dist/Copperline-The-Last-Siding-Void-Trial.zip --eula-file runs/demo-qa-server/eula.txt
```

The [island script](../../scripts/skyblock_trial.py) also has a `build` mode that requires a new archive name. Test the resulting copy before proposing a replacement. Bare `runClient` opens the clean MDK and `-Pguidance` opens the older quest pilot. Use the shipped `-Pdemo` launcher for Copperline.

## Where a change belongs

The [runtime sources](../../demo/src/main/java/dev/mycraft/copperline) use the registry namespace `mycraft`. [Copperline.java](../../demo/src/main/java/dev/mycraft/copperline/Copperline.java) wires content and player events. Some commands use NeoForge event subscribers and register outside this class. [GameTests](../../demo/src/testmod/java/dev/mycraft/copperline) live in a separate source tree which the release build excludes.

| Work area | Start here | What to protect |
| --- | --- | --- |
| Project Table and kiln | `ProjectTableEntity`, `CountedTableDrawer`, `ProjectCraftPayment`, `ProjectAutoCraft`, `PackedWorkshop`, `IntegratedKilnEntity`, `KilnItemPort`, `MachineItemSides` | Test simulated extraction, real transfer, blocked inventory and breaking/replacing the block. Check that a paid craft, pinned recipe, side settings and stored items survive the round trip exactly once. [Table transaction details](../evidence/automatic-craft-transaction.md) |
| Refinery and hydraulics | `DryRefinerEntity`, `MillingColumnEntity`, `RollCrusherEntity`, `QuarryRefineryEntity`, `SiftingRecipe`, `CompactWaterMillEntity`, `HydraulicWashingChamberEntity`, `ThermalExchangeEntity` | Check the bottom outlet with an actual hopper after changing grade mid-batch. Previous mixed stock must remain retrievable. Check recipes, stress, signs of rotation, fluid and backpressure on the pinned Create release. [Mesh and outlet evidence](../evidence/refinery-meshes/README.md) |
| Mining, shop and early hand actions | `MiningSkill`, `MiningShop`, `HandSifting`, `mixin/MiningPistonMixin` | Exercise both hands, Ultimine's real connected harvest, re-placed stone, and a purchase across an XP-level boundary. Tests are `HandSiftingGameTests`, `MiningTradeGameTests`, `MiningShopGameTests`, and `MiningUltimineGameTests`. [Rates and prices](../mining.md) |
| Freight, travel and player guidance | `StationEndpoint`, `FreightStationEntity`, `PassengerService`, `Journal`, `IntegrationPlan` and [authored chapters](../../demo/content/chapters) | Separate crew quest completion from each player's native proof. Use a real shipment or processing event when a quest claims one. Check pinning, loaded destinations, inventory room and ownership. [Authoring procedure](../authoring.md) |
| Recipes and client behavior | [Pack recipes](../../demo/src/main/resources/data/mycraft/recipe), [Create namespace overrides](../../demo/src/main/resources/data/create/recipe), [JEI](../../demo/src/main/java/dev/mycraft/copperline/compat), [screens](../../demo/src/main/java/dev/mycraft/copperline/client), [mixins](../../demo/src/main/java/dev/mycraft/copperline/mixin) | A recipe collision can change what is actually processed. Compare loaded recipes with both JEI and a real machine. Screen layout, wheel gestures, container buttons and click behavior need a real client check. |

The [demo mod lock](../../demo/mods.lock.json) supplies filenames, source links, SHA-256 and exact versions. The eleven external pins at handoff were Create 6.0.10, JEI 19.76.1.484, Jade 15.10.6, FTB Chunks 2101.1.24, FTB Quests 2101.1.39, FTB Teams 2101.1.12, FTB Library 2101.1.40, FTB Ultimine 2101.1.15, Inventory Tweaks ReFoxed 1.21.1-1.4.0, Architectury 13.0.12 and MezzConfig 0.7.1. Create also embeds dependencies. The lock stores Jade's full version suffix. Extra jars lying in `.local/mod-cache/demo` are excluded unless named in the lock. The [profile wiring](../../gradle/guidance.gradle) selects compile APIs and runtime jars and stages the quest files. Gradle's `--offline` uses its cache; the separate sync helper can still fetch missing pinned mod files.

## Triage from what the player saw

* **A quest changed back or disappeared.** Compare the approved JSON, its native advancement and the generated SNBT and journal. Run the quest compiler and `check`. The launcher backs up divergent in-game FTB files under the instance's `.mycraft-quest-backups` before staging approved content. `-PkeepQuestEdits` helps reconcile an intentional editor change. Keep published quest identifiers stable so existing progress still resolves.
* **The play session behaves differently from the suite.** Check the actual instance, runtime version and recipe load errors in its `logs/latest.log`. Use a copy to reproduce the exact stack, face, tool, previous order and extraction path. For a hand action, include the offhand fallback and cooldown. A server fixture calling one item method will miss a client's second interaction.
* **A test fails, then unrelated item drops vanish.** Read the *first* exception. In the initial 0.25.0 Ultimine fixture, sending a shape/cooldown packet through a player with no channel interrupted FTB's batch and poisoned later tests in that JVM. The final test supplies an in-memory endpoint for HUD packets and runs the real harvest. A separate [FTB codec diagnostic](../evidence/ftb-gametest-bootstrap.md) explains the GameTest-only serial initialization setting. Ordinary gameplay configs were left unchanged.
* **Crash or unexpected item loss.** Capture the exact reproduction, version, stack and instance log/crash report. Keep before and after copies of the affected world if the player can provide them. Use a disposable copy for commands, survival reruns and rollback checks. A ZIP built from source cannot recover a player's table inventory.

## Evidence at handoff

The [final native suite log](../../.local/mining-025/tests-final.log) records **182 required tests passed**. The [imported server log](../../.local/mining-025/export.log) verifies the current archive booted with **7 chapters and 61 quests**. The Python authoring suite passed 17 tests during the release. [Earlier real-client and dedicated evidence](../evidence) is dated per feature. The [island report](../skyblock-trial.md) records a separate survival copy through the first hand-cranked Millstone, and distinguishes the supplied-Eyes portal check from the unaided opening. There is no complete timed 0.25.0 survival run through the End. The mining-rate estimate is a simulation. For a new claim about feel or elapsed playtime, record the starting items, actual player actions and observed time on a fresh copy.
