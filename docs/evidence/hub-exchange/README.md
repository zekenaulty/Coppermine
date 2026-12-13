# Millwright's Exchange, portals and refinery heat

Source qualification on 12 December 2026, in the isolated `codex/clockwork-hub` worktree. This is PR evidence, not an installed-player release or a continuous survival playthrough.

![The Millwright's Exchange](exchange.png)

## Hub and guidance checks

The new hub was generated and rebuilt in a disposable Hub save. The native suite verifies the 8 RPM four-wheel drive, its five physical gear stages and 256 RPM gauge; a compact water mill actually produces sand; the tower crown has live shaft power; the solar-gallery mixer turns under a real water mill; and nine unobstructed panels supply Kindled heat at noon. A fresh native player earns the existing first-turn and geared-line lessons by inspecting the working exhibits. The hub scan rejects any Project Table or Advanced Refinery in its design envelope.

The client screenshots below were inspected at 1280 × 800. They come from Minecraft's framebuffer in a separate client, driven through the private server and test-only capture harness. No desktop input was sent to the owner's play-test client.

| Surface | Observed result |
| --- | --- |
| [Floor gate and Jade](floor-gate.png) | Gate sits flush with the deck. Destination and empty-hand control fit the hover panel. Recipes and travel information are registered with JEI. A manual JEI recipe-click walkthrough was not performed. |
| [Field manual](field-manual.png) | 21 compact pages, with a complete readable opening page. Normal written-book rendering, a craftable personal copy, and read-only hub lectern copies. |
| [Refinery controls](refinery-hearth.png) | Refine reports internal Kindled heat. The Hearth return control and tooltip fit without overlapping the storage count. |

The [docked crew](crew-gallery.png) illustrates operator positions. Rivet stands on a dry copper marker beside the drive; the flume end wall stays intact. There are no scripted patrols, fabricated workstation production, refineries or Project Tables in the public hub. Remote point pathing remains outside this change. The toothed copper crown is architecture; its small central Create gear and the exposed shaft are the powered mechanism.

## Portal and team-home checks

The native suite covers independent per-world plots, idempotent repeated claims, migration of a legacy home, persisted active return world, moved arrivals, obstructed headroom, dirt-path and slab flooring, all five portal pickup types through the server game-mode interaction, and release of a moved Wild Gate's reciprocal link.

The disposable real client/server supplied the dimension boundary that GameTests lack. The review player used the hub's Sky gate and crafted direct gates from Sky to Stone to Ocean. All three addresses remained registered to the same owner. After saving, stopping and restarting the server, each founded home was revisited without claiming another plot. In survival, the public gate could not be picked up; the lectern opened and rejected Take Book; the copper wheel inspection remained usable.

Fresh home templates initially exposed a safety-check error: a 15/16-high dirt path was rejected as unsupported. The corrected arrival check accepts the shared start and preserves floor/headroom validation. The `home set` command rounds the standing position upward so a player's feet on a path or slab do not save the floor block as their arrival. Terrain and the shared start builder were not edited.

## Refinery heat checks

The native tests run a real smelting tray without heat, restore heat below, verify a capped installed hearth takes priority over hotter external heat, preserve the paid hearth and its store through packing, and use internal heat for actual brass mixing while the bottom stays free. A connected receiver shares the real watt budget; the source is not duplicated per endpoint. Redstone holds the reserve. Lava may fire the fan kiln but cannot satisfy the basin alloy heat requirement.

The live player's actual Refine menu returned one installed hearth and refused a second refund. Native coverage separately verifies retained heat and cap. These checks do not establish every possible modded heat provider or third-party claim integration.

## Reproduction and limits

Run the feature suite from this worktree with Java 21:

```powershell
.\gradlew.bat -Pdemo -PcopperTests runGameTestServer --offline --console=plain
py -3 -m unittest discover -s scripts -p '*test.py'
py -3 scripts/quests.py check
.\gradlew.bat -Pdemo assemble --offline --console=plain
```

`HubReviewCommands` and `HubReviewCapture` exist only in the test source set. The command harness checks the private review server's port and world name; the capture harness accepts requests only while connected to that loopback review server. The disposable server/client used serial mod initialization (`maxThreads = 1`) to avoid the existing Architectury/FTB codec-registration race; no ordinary gameplay configuration is changed by this PR.

**All 463 required native GameTests passed**, all 18 Python authoring tests passed, the quest compiler check passed, and the ordinary production assemble succeeded. See [verification.json](verification.json) for the native/live receipts. New Hub saves build the campus. Existing hubs are deliberately not rewritten on load: `/copperline hub rebuild` is an operator action that replaces the public design envelope and any operator changes inside it. Played saves were not opened or altered. Stone-world terrain, FE generation and mobile golem pathing remain separate work.
