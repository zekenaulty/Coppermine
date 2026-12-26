> **Archived support handoff.** Antigravity left development on December 25, 2026. Keep this record for historical credit and earlier playtest results. Its launch, workspace and assignment instructions have expired. Start with [AGENTS.md](AGENTS.md) and [continuity](docs/agents/continuity.md) for current guidance.

> Latest implementation: Copperline **0.36.1**, December 10, 2026. Read [Advanced Refinery and benchhands](docs/advanced-refinery.md) and the newest [support-log entry](docs/handoff/support-log.md) before using older build notes below.

> December 12 refinement: [progression audit, shared station UI, clockwork golems and skill progression](docs/audits/copperline-refinement-2026-12-12.md). Its receipt distinguishes the tested source branch from the installed client and preserves the older release notes below as historical evidence.

# Copperline · Antigravity handoff

Prepared December 7, 2026 for six days of support on the shared Windows workstation. **Copperline 0.25.0 is playable. Keep the player’s island and factory intact.** The best next test is a player earning their way from a pick to a powered drill, then using the time that frees up to send an actual shipment home. It exercises the new economy and the original reason for building a factory.

## Where to start

| If you have… | Read or do this |
| --- | --- |
| Two minutes | Read this page. Run from `C:\Users\Zythis\Documents\ChatGPT\MC Modpack`. The normal launcher is [Play Copperline.cmd](Play%20Copperline.cmd). If the player is already in-game, leave that session alone. |
| A player asking how a machine works | [Gameplay and support guide](docs/handoff/gameplay.md). For the island opening use [The Last Siding](docs/skyblock-trial.md). For XP use [Ada’s mining ledger](docs/mining.md). |
| A bug to reproduce or a build to ship | [Engineering runbook](docs/handoff/engineering.md). It identifies source owners, mod pins, test profiles, packaging and the save paths those commands use. |
| A decision about what to build next | [Six-day playtest and design plan](docs/handoff/six-day-playtest.md). Start with the first reproducible player friction. The days are suggestions, and no work has been scheduled. |
| A change ready for the next maintainer | Add one entry to the [support log](docs/handoff/support-log.md). Include the player's symptom, tested build/world, evidence and what remains untested. |

## What the owner is trying to make

This is an expert tech-and-magic pack with a mystery at its center. On an empty island, four cobbles and a mesh give the player their first andesite and iron. A shaft can turn a mill. A working mill can earn the parts to build its successor. Eventually the quarry can send its first real load home. **The payoff is something the player can now do or somewhere they can now go.** A more expensive casing alone is a weak chapter ending.

Keep these playtest decisions when fixing or extending it:

- Teach a real assembly, recognize it doing useful work, then let the player manufacture the compact block. Keep the original build viable. Preserve input costs, speed, stress, fuel or working fluid unless an upgrade explicitly changes them. The kiln’s thermal attachment is a model for improving a machine the player already loves.
- Give useful, intentional rewards. A mill drawing opens the option to buy a drill. A successful assay earns parts for the next machine. Occasional mineral finds are welcome during repetitive mining. Unrelated loot boxes, passive infinite resources and mandatory piles of currency work against that economy.
- Respect the player's workshop. A packed table should return its contents, drawers and pinned recipe. A kiln should return its work and side settings. A pure-gravel order should put gravel in the outlet even if old mixed stock still exists. An unloaded freight destination should explain why nothing moved and leave the parcel safe.
- Use a real game view, actual outlet inventory, or unloaded/reloaded machine to answer physical questions. For quests, observe the act the story describes. Keep story facts and quest IDs independent of the UI so future Terra drafts can link to them. Ada, an actual station, and a mysterious cargo are a better fit for this world than a detached puzzle room.

## Exact handover state

| Artifact or result | What we have |
| --- | --- |
| Playable pack | [Copperline 0.25.0 launcher import](dist/mycraft-demo-0.25.0.zip) · SHA-256 `9aa841ca3db31ebe02ad6f6db12ad4c11523c7fa1c0933f8f42fb65eb5717bde`. Minecraft 1.21.1, NeoForge 21.1.268, Java 21, Create 6.0.10. [Full mod inventory](docs/installed-mods.md). |
| Pristine island | [The Last Siding world](dist/Copperline-The-Last-Siding-Void-Trial.zip) · SHA-256 `341f27b1294a9597b7f2b3f7c11911c2e0a2178089866ceded91601269189791`. This is the template for fresh runs. The similarly named folder under `runs/demo-client/saves/` contains the player's progress. |
| 0.25 verification | All **182 required NeoForge GameTests** passed. All **17 Python authoring tests** passed. The exported pack booted, loaded **7 chapters / 61 FTB quests**, and shut down cleanly. The compiler separately emits **42 native journal entries**. The [support log](docs/handoff/support-log.md) identifies the receipts. |
| Checked during handoff | Rehearsed the distributed island ZIP against the exported **0.25.0** pack in a fresh disposable server. Starter cargo, void, five cobble regenerations and both source fluids passed. The existing client log also showed **0.25.0** and an integrated-server login. Nobody operated the player's client as part of this handoff. |
| Limits of the evidence | An earlier scripted survival copy reached a real hand-cranked Millstone and iron fines. Later machines, diamonds and the End gate have separate tests. The gate test supplied the Eyes. Neither that nor the new map rehearsal proves a continuous survival journey, six days of server stability, or whether the mining payout feels right. |

The latest player-facing change is mining progression. Real pick harvests give marks, including FTB Ultimine. Finds pay ordinary vanilla XP, and Ada sells supplies for points through `/copperline shop`. The first pocket is guaranteed within 12 strokes. A drill costs 48 XP **after** filing the Millstone gravel drawing. Earlier hand-sifting could place the offhand cobble on a failed click. The fix covers misses and cooldown, and putting the mesh away restores ordinary building. The same Fiber Mesh fits the refinery later.

## First support session

1. **Identify the instance.** Ask which save only if it’s genuinely ambiguous. A report might come from the island, First Departure, or the quarry showcase. Check the version in the instance’s `logs/latest.log`, the face clicked, both hands, machine order and what was already in the output hopper. Capture the actual symptom before changing recipes.
2. **Reproduce one player action.** For an island report start a separate copy of the pristine island. For a routing report, run a counted stack through an isolated machine and count both outlets. For a quest, check whether its witness is per player and its reward per crew. Make a separate backup of a closed save before any requested migration. A source snapshot contains no played worlds.
3. **Make one useful change and prove it in the same place.** Keep an existing-save case alongside a clean start. A GameTest is good for transactions and blocked paths. A control, tooltip, keybinding or JEI change also needs a real client interaction. Confirm whether a feature is in the dev build, in the exported ZIP, or actually loaded by the player before calling it available.
4. **Leave the next person a short entry.** Start with what changed for the player. Give the build, evidence and next unanswered question. Keep speculative additions in the six-day plan.

## Recovery and transfer

At this cut Git reported **no commits, no tracked files and no configured remote**. The working directory is the editable original. The release ZIP is a launcher distribution and omits Java sources. A `git clean`, a reset, or an assumed remote checkout would jeopardize the project.

The dated local baseline is `dist/Copperline-maintainer-0.25.0-2026-12-07.zip`. It contains the source, tests, wrappers, player guides, evidence, these handoff notes and the two exact release artifacts above. It excludes played saves, Gradle caches, downloaded dependency jars, logs and machine-local helper instances. It can rebuild using the pinned dependencies once they are available. Run the following from the workspace to verify every member against its manifest:

```powershell
py -3 scripts/handoff_snapshot.py verify dist/Copperline-maintainer-0.25.0-2026-12-07.zip
```

To rehearse a recovery, extract it into a **new directory** and run the Python tests there. Keep an independent backup on a different disk or remote if the owner chooses one. The dated archive on this disk protects against workspace edits and cannot protect against losing the disk. [The snapshot utility](scripts/handoff_snapshot.py) accepts a new filename for a later cut and refuses to overwrite an old one.

This handoff is local to the workspace. It contains no player credentials or chat transcript. It establishes neither a remote delivery nor a running Antigravity session. If you are Antigravity opening this file, start with the owner's current request and the first unfinished item in the support log.
