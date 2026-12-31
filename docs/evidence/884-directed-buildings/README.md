# Building entrances · directed engineering evidence

**Astra · Deep (Deep Cloud QA/Repair) | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

For #884. Keep this separate from unprompted discovery. No human or blind result is implied.

## Setup

Code `06189bf04035a4ab96710b36a3848b0b08a43fdc`, based on #904 `2b73189518ecdf857f59b48881ab943f32d2a427`. Production jar SHA-256 `ce7fc4e3385b7cc1d659c7896560a4813bffe55eafe63e5956b7b5de779c9570` passed the packaging check. This is the first local screen pass before final review and integration. Disposable offline loopback dedicated server, matching McBotty client, 1280 × 800, GUI 640 × 400, base assets. Survival interactions. RCON staged terrain, materials, test parts, power cuts, player and resident positions. No estimate of the time or cost of acquiring those inputs. These are direct frame captures.

## Same press through three entrances

Copy a disposable village with an existing commissioned Tier II pressing house facing south, before any plaque exists. The first floor corner in this run was (32, −60, 32). From the [original press](legacy-press-a.png) choose **Fit plaque · free** and give the site a name. Compare the eight characters at the top of each view.

| Entry | Result |
| --- | --- |
| [Shift-use the original press with a Smart Omni-Tool](machine-a.png) | South Foundry, 79dfa487 |
| [Use the plaque with an empty hand](plaque-a.png) | Same name, ID, tier and press coordinates |
| [Village Noticeboard](notices-a.png) → [Buildings](directory-a.png) → [View](listed-a.png) | Same record with return to directory |
| [Upgrades](upgrades-a.png) → [Plan and bill](bill-a.png) | Tier III barrel feed. Installed credit, 86 keep and 56 add. Back returns without starting. |

At the door, standing about 2.8 blocks from the plaque, remove the water source at (27, −59, 34) and wait for the wheel and face to update. [Overview identifies the stationary hub](power-a.png). Restore the source and check the press again. Its speed returned to 16 RPM. Running here means a working drive, independent of recipe output.

| With water | Without water |
| --- | --- |
| ![Running, barrel feed available](working-a.png) | ![No power, barrel feed still available](stopped-a.png) |

## Personal copy, break, replacement, restart and tier change

1. Print another pressing house from the learned shelf. Place the sheet on (43, −60, 32) facing south. Stage its four corner posts, roof, Depot, Mechanical Press and hand crank. [Completion](fresh-884.png) fitted the new face on its own. Name it North Foundry and [compare both sites](two-a.png).
2. Mine the second face in Survival. The fence still passed the server block check. Reopen [at the press](removed-a.png), [rename it](renamed-a.png) and [fit a replacement](replaced-a.png). Its block entity at (43, −58, 31) still linked to `44df66b5-02a9-4fa1-ad6c-5640d6a53a27`. South Foundry at (32, −58, 31) still linked to `79dfa487-3beb-4195-82eb-f917601026a7`.
3. Choose **Start upgrade** via the second plaque. Swap its crank for a shaft and fit the first cog. Open [its guide](before-restart-a.png). Go to the board and [check both names](two-renamed-a.png). Browse [Clockworks at the other press](other-bill-a.png), then close the preview and stop the server cleanly.
4. Start a new dedicated process on this disposable copy. Check [the two records](reloaded-a.png) and [the guide after reconnect](after-restart-a.png). The same River Press still showed 78 keep, 11 add, no swaps or obstructions, first missing cog (40, −58, 34).
5. Stage the remaining drive, wheel and channel. Use **Active guide** on the replacement plaque and [Finish](ready-a.png). [River Press reached Tier II](river-water-a.png) under the [same ID](upgraded-a.png). [Both presses](two-water-a.png) were running. Server speeds were −8 and 16 RPM respectively.

## Public building and distance controls

Accept Footpath lanterns after browsing. Anchor at (26, −60, 24) facing south, supply the 5 × 3 floor, four posts and lanterns, then claim through the board. [Public plot](walk-directory-a.png) and [plaque](walk-face-a.png) show its use and explain the absence of further tiers.

[Another bell and board](far-notice-a.png) around x=132 showed [no sites from this town](empty-second-town-a.png). A board at (−7, −59, 27) near the original settlement's bell showed [River Press as Unknown](remote-list-a.png) beyond 48 blocks. [Editing](remote-overview-a.png) and [starting](remote-lock-a.png) were unavailable. The [full plan](remote-plan-a.png) remained available. This distance observation does not establish chunk unloading.

## Server controls

Run `bash ./gradlew --offline -Pcoppermine -PcopperTests compileJava runGameTestServer -PgameTests=building_plaques,workshop_upgrades,workshop_tiers,workshop_drives,workshop_turns,construction_workshops,construction_blueprints,mill_upgrade,mill_routes,press_clockworks,commission_routes,starter_workshops` on a disposable test world. All 155 required tests passed. Five new tests cover the raised and floor mill, stale and visitor edits, a noticeboard menu mismatch, stock and paid reservations, accepting a job after preview, genuinely absent chunks before and after browsing, and public garden recovery with a normal sign at the first corner. The mill control seeds the retained earlier trial format with an attempt and partial batch marker, browses seven options on the other mill, and compares the ledger and machine data including the attempt. That is staged legacy progress. Current guides use live installation checks and no longer require a production trial.

## Branch comparison and the pending #890 interface

Second directed check. Local source combined #884 `c939078620088bc059fe84dad45c60e0bd59bfca` with only the `coppermine/src` delta from #904 to Dispatch's `7b01dd29b0f3346a50a8893ee73b68069d536b35`, then the small #884 pavilion adapter and its seventh test. This temporary combination was for compatibility. The automatic build and main are separate gates. Local jar SHA-256 `1916be08ca17d4d3f61aec424287603351530e4d761d094d8bd6c719c671858d`. The focus filter above plus `construction_golem` passed all 174 tests including six from the pavilion work.

The plaque now tells players to use an empty hand. [Working](working-b.png), [water cut](stopped-b.png), [obstructed by the next tier's barrel](face-active-b.png). The original press opened the same 79dfa487 screen from the [plaque](plaque-b.png), [machine](machine-b.png) and [directory](listed-b.png).

1. Use the Footpath lanterns save from the first pass. Claim a Milling house at (54, −60, 32) with its floor Millstone. Start Tier III through South Foundry’s plaque. Fit one barrel at (31, −59, 32).
2. Compare [South Foundry before](press-before-b.png) with [South Foundry after](press-after-b.png). In between, go to the mill, select [4A](ore-b.png), open [Ore mill](ore-plan-b.png), return, select [4B](crush-b.png), and open [Crushing plant](crush-plan-b.png). Starting was locked. Both bills were readable. On return the press guide still had 87 keep and 55 add, the first missing funnel at (31, −59, 33) and the same site ID. Deliberately cancel this partial guide after that comparison. The barrel stays put.
3. Accept and claim a [Meeting canopy](canopy-b.png) at (16, −60, 32) facing south. Place the standing Bell at (14, −59, 35), a north-facing Noticeboard over it and the Schematic Table at (15, −59, 35). [Entrance](pavilion-face-b.png), [Overview](pavilion-b.png) and [directory](pavilion-list-b.png) recognized the furnished Village Pavilion. The site kept its original ID. The regression separately removes the table to test the return to the canopy name with a custom display name preserved.

## Native placement review on the refreshed PR

Candidate `13e3f2545f7865a46d7eab4dc4d7cea5401be4ae` on #909. Local package SHA-256 `8419cfe1d90f5be8e0d997a1b3296833c876208684d4e71cf7a378f99df71584`.

The earlier revision `ac3385c0c17f` failed the new `nativeVetoLeavesTheSiteIntactWithoutFittingOrBindingAPlaque` control with “automatic plaque ignored the owner placement veto”. Run the same focused filter with `building_plaques`, `construction_golem` and the receipt controls. All 186 required tests passed on the corrected revision. A temporary server listener vetoes the original builder’s automatic fit and a later request through the machine. Neither leaves a plaque or a binding. Once removed, the listener no longer prevents a free fit. This is a staged server check.

For the allowed path, restart the disposable dedicated fixture from the second check. In Survival, empty-hand mine the mounted plaque at (32, −58, 31), open the [original press](ready-c.png) with the Omni-Tool, select [Fit plaque · free](fitted-c.png), then open the [replacement](reopen-c.png) empty-handed. The name South Foundry, Tier II and ID 79dfa487 persisted. The full site UUID in block data matched before and after. The [entrance](front-c.png) shows Running and the separate barrel feed cue. This checks the corrected build with normal placement allowed. No external claim mod was used to induce a denial on the client.
