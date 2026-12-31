# Workshop drives · directed engineering checks for #887

Contains answers. Keep separate from discovery trials. Tested on December 30 Central, with a disposable NeoForge 21.1.268 dedicated server, Create 6.0.10 and a matching McBotty client at 1280 × 800, GUI scale 2. The operator staged buildings, replacement parts, player position and one ingredient. The Survival player used the actual Smart Omni-Tool without an Engineering attachment, selected the guide, loaded the Depot and finished each tier through the normal UI. This checks a retrofit on a claimed building. It does not measure unaided discovery, crafting cost or earning progression. The wrench changes in #891 are separate.

| Build | Commit | Coppermine jar SHA-256 |
|---|---|---|
| Main after #892 | `280c3275dcc0e0c3c22bdbc4953f9af830289e47` | `587fa751477106421cee7bee2ac45b41d5682497a93b2f6c45980b026935a478` |
| Local release package | `e7a8d172144181faf18a9e4ffddf92b8bcd9f902` | `2c30257d5d0982b156378182157669a8b903ef597d01c74263b2422058a77d85` |

## Carry a saved guide across versions

Use a claimed Pressing House facing south. Our starting corner was (32, −60, 32), building 79dfa487. On #892, select the Tier II guide, install the water drive and leave the Depot empty. Choose Test once. Reopen with Shift + Use on the press. [All 89 cells kept, waiting for pressing](waiting887.png). Stop the server cleanly and keep a disposable copy here. On the old build [just the correctly aligned 2× box](pre887-gear.png) drives the press at 16 RPM but fails inspection. The old basic mill experiment also left water outside the race, so its extra blocked square does not establish a machine fault.

Load the saved Testing copy on the candidate. Keep the original press, Depot and cogs. For each row reopen the guide. Wait for the network to settle after fitting a part. Read the press Speed and the hub Network Stress and Capacity. The sign below is Create's signed shaft speed. In overload the network may still carry theoretical speed in NBT, so check actual stopped motion and the server refusal too.

| Drive at (27, −58, 34) | Connection at (28, −58, 34) | Press RPM | Load / available SU | Server and guide |
|---|---|---:|---:|---|
| Wheel | X shaft | −8 | 64 / 256 | [Ready](post887-stock.png) |
| Wheel | 2× HIGH west | +4 | 32 / 256 | [Blocked, HIGH east required. No purchase](post887-wrong.png) |
| Wheel | 2× HIGH east | +16 | 128 / 256 | [Ready](post887-geared2.png) |
| Wheel | 8× HIGH east | stopped | 512 / 256 | [Overload, Finish disabled](post887-over.png) |
| Compact at 32 | X shaft | −32 | 256 / 1,024 | [Ready](post887-compact.png) |
| Compact at 32 | 2× HIGH east | +64 | 512 / 1,024 | [Ready](post887-both.png) |

A direct command flip of the powered gearbox left an empty cell on one attempt. The guide marked it missing. For the geared row above I disconnected it, fitted HIGH east, restored the wheel and waited for flow. Command replacement is not a wrench test.

[Installed drive](post887-drive.png). Collect the old source, dam the old outlet at (27, −59, 33) and place a full block at (26, −59, 35). Put a bottom cobblestone stair at (26, −59, 34) facing west. Waterlog it. The back closes the lot edge and the current runs east under the mill. Set the mill to 32 RPM **before** connecting the 2× box. The stock gear pair stays where it was.

## Finish and restart

1. Finish II with the Depot still empty and no production. The legacy proof markers cleared from the press and Depot. Open Guide all for III. Supply one copper ingot and use it on top of the Depot. The press recorded one operation and the Depot held one Copper Sheet. The new outlet transferred that sheet to the front barrel at (31, −59, 32). No selected sample filter or new ordered run was required.
2. Stage the remaining additions following the existing guide. [III kept 142](post887-auto.png). Finish, then fit the rear Project Table and Press Golem on a separate 64 RPM sealed drive. [IV kept 181](post887-four.png). Finish and add the assembly dock, another independent drive and the hammer detail. Leave both workers without orders.
3. Stop the server cleanly with the Tier V guide active. Restart the dedicated server and reconnect. [V kept 190, Finish available](post887-restart.png). Confirm the same building ID and choose Finish once. The original mill retained 32 RPM. The press ran at +64 RPM, 512 of 1,024 SU. The front barrel still held one sheet.
4. Replace the inlet stair with stone. [Clockworks paused](post887-stopped.png), the guide named the cell and axis, and press speed fell to zero. Restore water. With just the shaft the press returned to −32 RPM at 256 SU. Refit the 2× gearbox. [Working at Tier V](post887-vboth.png), +64 RPM, 512 SU. The same sheet remained in the barrel throughout.

## Automated replay

On the candidate use a private test world and select these batches with the repository's focused GameTest procedure.

```text
construction_workshops,mill_routes,mill_upgrade,starter_workshops,workshop_tiers,workshop_upgrades,workshop_drives,press_clockworks,sawmill_stock
All 137 required tests passed :)
```

The 33 added cases are in `workshop_drives:0`. The 26 fan cases each run four cardinal houses, alongside two existing stock cases. They check actual current and treatment, goods, guard removal, interruption or reversal and recovery. The other seven cover press controls and preservation with the construction worker, delivery behind four saws, the mixer threshold, both upper mill routes, a geared floor mill and the fifteen real Clockmaker strokes at all four bearings. A legitimate salvage roll counts as a completed assembly attempt. The authored routes use Depots, funnels, chutes and hoppers. No moving conveyor-belt segment is coupled to the replaced shafts. The press production hook uses Create's belt-processing path over the Depot.

## Check both Clockmaker branches

Follow-up on [aff37dd](https://github.com/zekenaulty/Coppermine/commit/aff37dd5a16d1487b0645cc218d0eba74fb08704). The local release jar had SHA-256 `40de4937defc214dcddb1df2f4a7b42fdf581970e4bc3a4fe06389aa7ec7edad`. The added negative assertion failed on e7a8d17 after the last real assembly stroke. A backward gearbox on the press branch still transmitted power and the optional bench said it was ready.

Reconnect in the same disposable Tier V Survival world. Keep the original 32 RPM Compact Water Mill and stage the optional side bench. Use the unmodified Omni-Tool on the press, then open Clockmaker. Disconnect before each command-staged swap. Read the network load, press and hand speed at rest after reconnection. The barrel at (31, −59, 32) held the same one sheet throughout.

| 2× press box at (28, −58, 34) | Hand branch at (26, −58, 36) | Press / hand RPM | SU of 1,024 | Client |
|---|---|---:|---:|---|
| HIGH east | Shaft | +64 / +64 | 768 | [Powered](bench887-a.png) |
| HIGH west | Shaft | +16 / +64 | 384 | [Reconnect HIGH east on the press](bench887-backwards.png) |
| HIGH east | 2× HIGH north | +64 / −32 | 640 | [Reconnect HIGH south on the bench](bench887-north.png) |
| HIGH east | 2× HIGH south | +64 / −128 | 1,024 | [Powered at capacity](bench887-south.png) |

Restore the shaft to get +64 / +64 at 768 SU. This directed check measures the live guide and load. The four-bearing GameTest checks production separately. It now rejects the backward press box. The updated run passed all 149 required tests across 12 batches using the filter below. The five log-checker unit tests passed too.

```text
construction_workshops,mill_routes,mill_upgrade,starter_workshops,workshop_tiers,workshop_upgrades,workshop_drives,press_clockworks,sawmill_stock,blast_firing,blast_firing_safety
```

## Early Omni-Tool with the workshop guide active

On #898 main `70d21b4ec1456eeff77558d84a2beb8cf9a56530` plus #887, local commit `e0c25fc7fb869adcc11934e89a4337d7250d4491`. Local release SHA-256 `0a662024ad4aa7673ac99be15899156d70c43a801fd7abf139dc86769f44ffb1`.

1. Load a fresh **copy** of the #892 Testing fixture on the disposable dedicated server. Keep the empty Depot, old proof marker and original tool with no Engineering attachment. Stage a backward 2× box between the water wheel and cog. Shift-use the press to see the missing HIGH east correction. Stand three blocks north of the gearbox, looking south. Shift-middle-click to select Wrench. [Before turning](early887-preview.png) the press runs at +4 RPM, drawing 32 of 256 SU.
2. Use the exposed north side once while standing. [The press stops](early887-up.png). The next-turn preview now shows LOW west and HIGH east, matching the guide. Use that same face again. [The drive reconnects](early887-east.png) at +16 RPM on the press, 128 of 256 SU. Both clicks went through the client. No command rotated the box.
3. Choose Smart and Shift-use the original press. [Ready, 89 kept](early887-ready.png). Press Finish once. [Tier II recorded and Tier III explained](early887-finished.png). The server still reported 16 RPM, the Depot remained empty and its old WorkshopTestId was cleared. No recipe, sample run or book was needed.

All 155 required tests passed on this refresh, using the preceding filter plus `early_wrench,wrench_claims`. The five log-checker tests passed. This proves the compatibility of the two engineering changes on the specified build.

## Existing gearbox positions on the #901 refresh

[Candidate 50a09a35](https://github.com/zekenaulty/Coppermine/commit/50a09a35d01a139337aa97ece95bb9272edabd01) on `5907ac9622c83d7cc5c0ac8eae2681bf58541c02`, tree `9cd4cff33567b9c02dea233c207cbbd414ca6a64`. The checked local package had SHA-256 `deacb894ff20337c916931bb2e938f5712c4fece925be7d167d55e330a9b2207`.

**Early tool on this build.** Repeated the preceding sequence on a separate copy of the #892 save. [Before](live887-before.png) · [Wrench](live887-preview.png) · [stopped, LOW west and HIGH east preview](live887-up.png) · [running at 16 RPM](live887-east.png) · [89 kept](live887-ready.png) · [tier recorded](live887-finished.png). The press went 4 → 0 → 16 RPM. Finish cleared the old Depot marker with both the work surface and output buffer empty.

**Discriminating control.** Run the three fan tests in `WorkshopFanDriveGameTests` on the preceding code at `be31f71e6f419876e815e69cfeb44a8311382670`. Use only the new test source. All three failed. The 2× wheel drive reversed the airflow through the stock corner. With that corner corrected, both north-facing fans had safe flow at −16 RPM, but the server still demanded a horizontal Gearbox. The even-stage control with an Omni box was also safe at −32 RPM and also rejected.

**Regression.** Run the following filter using a new disposable GameTest world. The 159 required tests in 15 batches all passed. Five log-checker tests passed separately. The two new batches add 33 drive and four gearbox tests. The latter cover the three four-bearing fan cases plus a real guide, worker and stale Finish. The geared mill, mixer and side-bench cases in the first batch now include compatible turns as well.

```text
construction_workshops,mill_routes,mill_upgrade,starter_workshops,workshop_tiers,workshop_upgrades,workshop_drives,press_clockworks,sawmill_stock,blast_firing,blast_firing_safety,early_wrench,wrench_claims,workshop_turns
```

**Two real gearbox turns across a dedicated restart.** On a copy of the Tier V bench save, disconnect both stock horizontal turns. Stage a Gearshift Gearbox at (26, −58, 34) and an Inverted Gearshift Gearbox at (26, −58, 37). Keep both on Y with no signal. Check the server states and open the side guide with the unmodified tool [before stopping](turn887-before.png). Stop the dedicated process and start another on the same save. Reconnect and [open it again](turn887-reloaded.png). Both times all 31 cells were kept, nothing was billed and both block IDs, axes and unpowered states matched. Corner inputs +32 and −32, press +64 and hand −64 RPM. The same sheet remained in the barrel and the drive used 768 of 1,024 SU. The fan current and the worker accounting were checked in GameTests. The reload check used the bench.
