# Remote forge, Hub travel and Peaceful gates

December 25, 2026 · Astra · Steward · [#414](https://github.com/zekenaulty/Coppermine/issues/414) · [#604](https://github.com/zekenaulty/Coppermine/pull/604) · [Original audit](../../gameplay-audit/README.md)

| McBotty build | Source | Frozen jar SHA-256 |
|---|---|---|
| Before | [faf8c90b](https://github.com/zekenaulty/Coppermine/tree/faf8c90b5eb44a231a81896c856ff6890c1be552) | `fb8f5692b20c29a74762dbab7993ceac640ee3cd2be23bc5899e501ba6af4efa` |
| Candidate | [ac1ea248](https://github.com/zekenaulty/Coppermine/tree/ac1ea24870909e282e04c6dd2946497e664f12e7) | `667d7084ff9b2a70187439690ae2ce8d96e86acd92b8822e6ea46ace2f1f4ee4` |

Each run used a matching client and isolated dedicated server, fresh Hub seed 672941, Normal industry, one non-operator Survival player, playtest equipment, Minecraft 1.21.1, NeoForge 21.1.268 and Java 21. McBotty used virtual inputs at 1280×720, scale 2. Server commands provided fixtures and measurements. Screenshots are original captures. Time below is server game time in ticks. The CI suite uses the PR head, which also includes tests, guides and newer main changes. The five repaired Java files match the PR. Audio and performance were outside this check.

## C1 · Remote forge permissions

Use a stone brick pad at Y 180 in Sky and a safe arrival in Stone. For this test only, keep the worksite ticking with `/forceload`. Stand in Sky at (88.5,181,85.5). Place a Companion Golem and fit it by using a Copper Omni-Tool. Crouch-use a second Omni-Tool to select the companion, then crouch-use the Cobbleforge at (90,181,88). Confirm the job and at least one cut. Move the online owner to Stone, keeping the forge's coordinates unclaimed there. Confirm autonomous work continues.

Create a server team with `ftbteams server create forgeqa` and read its short ID as in [the wand fixture](../../../tools/mcbotty/scenarios/wand_protection.py). Freeze ticking. From the server run `execute in coppermine:home_sky positioned 90 181 88 run ftbchunks admin claim_as forgeqa#<short ID>`. Check exactly one chunk was claimed. Take another sample before unfreezing, then two after. This uses a real FTB Chunks claim and a server team in place of a second logged-in player.

Read the forge’s `Progress`, the worker’s `WorkSites`, `Companion.Workshop` and position, and the owner’s dimension and `XpTotal`. Columns distinguish the two forge tracks, stored cobblestone, companion Mining practice, fitted Omni-Tool Mining XP and accumulated damage, and player XP. Only the claim transition is frozen. Samples while ticking read the fields in succession. Compare within each run because the two players had different starting histories.

### Before

With the owner away, 20 cuts became 29 after the claim. The extra nine cobblestone, practice, tool XP and wear are visible in the second sample. The forge had reached 39 cuts by the time the [owner returned and received the denial](before-return.png). The claim was unchanged. That local control shows that the worksite really denied this operator.

| Sample | Owner world | Link | Tick | Forging | Honing | Cobble | Practice | Tool XP | Damage | Player XP |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| present | home_sky | linked | 8437 | 12 | 12 | 12 | 12 | 12 | 12 | 0 |
| remote1 | home_stone | linked | 8527 | 14 | 14 | 14 | 14 | 14 | 14 | 0 |
| remote2 | home_stone | linked | 8692 | 20 | 20 | 20 | 20 | 20 | 20 | 0 |
| before-revoke | home_stone | linked | 8694 | 20 | 20 | 20 | 20 | 20 | 20 | 0 |
| after-claim | home_stone | linked | 8694 | 20 | 20 | 20 | 20 | 20 | 20 | 0 |
| revoked | home_stone | linked | 8873 | 25 | 25 | 25 | 25 | 25 | 25 | 0 |
| revoked2 | home_stone | linked | 8983 | 29 | 29 | 29 | 29 | 29 | 29 | 0 |
| returned | home_sky | released | 9436 | 39 | 39 | 39 | 39 | 40 | 37 | 0 |
| still | home_sky | released | 9511 | 39 | 39 | 39 | 39 | 40 | 37 | 0 |

### Candidate

**Complete and verified for this transition.** With the [site linked](assigned.png), the remote worker advanced from 7 to 12 cuts. The server team claimed Sky chunk (5,5) on tick 8047. The [denial reached the owner in Stone](revocation.png). The link cleared, both counters remained 12 and the entire saved workshop matched the pre-claim sample through tick 8591, including cargo, pocket ledger, tool and practice. A distance-limited query in Stone found the golem beside its owner. After removing the claim and returning, work remained stopped until the player [linked the site again](resumed.png). The next sample showed 17 cuts.

The first local sample straddled a cut between reading the forge and reading the worker. The claim samples on tick 8047 were taken while frozen. Player XP was already 2 from the preceding boundary test.

| Sample | Owner world | Link | Tick | Forging | Honing | Cobble | Practice | Tool XP | Damage | Player XP |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| present | home_sky | linked | 7818 | 4 | 4 | 5 | 5 | 5 | 5 | 2 |
| remote1 | home_stone | linked | 7884 | 7 | 7 | 7 | 7 | 7 | 7 | 2 |
| remote2 | home_stone | linked | 8046 | 12 | 12 | 12 | 12 | 12 | 12 | 2 |
| before-revoke | home_stone | linked | 8047 | 12 | 12 | 12 | 12 | 12 | 12 | 2 |
| after-claim | home_stone | linked | 8047 | 12 | 12 | 12 | 12 | 12 | 12 | 2 |
| revoked | home_stone | released | 8224 | 12 | 12 | 12 | 12 | 12 | 12 | 2 |
| revoked2 | home_stone | released | 8326 | 12 | 12 | 12 | 12 | 12 | 12 | 2 |
| followed | home_stone | released | 8591 | 12 | 12 | 12 | 12 | 12 | 12 | 2 |
| returned | home_sky | released | 8764 | 12 | 12 | 12 | 12 | 12 | 12 | 2 |
| reassigned | home_sky | linked | 9172 | 17 | 17 | 17 | 17 | 17 | 17 | 2 |

See [the permission rule and upgrade checks](../../dependency-integrations.md) and [the real-claim, held-reward and wilderness GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/CompanionWorkGameTests.java).

## M1 · Hub travel

[Before](../noticeboard-258/README.md#hub-travel), a walk from (0.5,64,31.5) without using an exhibit had already raised charted chunks and the helmet Travel counter from 1 to 3.

**Complete and verified in the candidate.** The fresh login, [walk across Z 32](hub-crossed.png) and full disconnect and reconnect on the claimed side all gave zero. The server had zero connected players during the disconnect. The test then used teleports to cross chunk lines in Sky and on a platform at the Hub rim. In Sky we covered columns X 0–4, Z 0–2, including the same X and Z as the Hub spawn. Back in the Hub Overworld, X 47 is in the last protected chunk and X 48 is outside it.

| Candidate sample | Game tick | Player position | Charted | Helmet Travel | Player XP |
|---|---:|---|---:|---:|---:|
| Walk | 4209 | 0.95, 64, 38.01 | 0 | 0 | 0 |
| Rejoin | 5612 | 0.95, 64, 38.01 | 0 | 0 | 0 |
| [Sky](home-15.png) | 6106 | 64.5, 171, 40.5 | 15 | 15 | 0 |
| Protected column | 6302 | 47.5, 101, 1.5 | 15 | 15 | 0 |
| Outside | 6351 | 48.5, 101, 1.5 | 16 | 16 | 2 |
| [Step back in and out again](first-outside.png) | 6401 | 48.5, 101, 1.5 | 16 | 16 | 2 |

Read `/coppermine exploration`, `TravelAtlas.Charted`, helmet `CopperEquipment.Travel` and `XpTotal`. Absent counters on fresh login count as zero. No balances were seeded. The regular [home control](../../../coppermine/src/testmod/java/dev/zythis/coppermine/HubDemonstrationGameTests.java) runs in CI. The separate [native Hub GameTest](../../../coppermine/src/testmod/java/dev/zythis/coppermine/ServerClaimHubGameTests.java) is opt-in and was compiled only. This client check measured the atlas and equipped helmet directly.

## E1 · Peaceful ruin access

[Before](../noticeboard-258/README.md#tide-pump), the solved Tide Pump’s compass hit the iron bars. Removing one bar by command let the player hit the seal with exactly the same aim.

**Complete and verified for each intact template.** On Peaceful, place each `coppermine:expedition/v1/` template in loaded Sky chunks at (0, Y, 0) without rotation. Enter the encounter, use a vanilla compass on the unsolved bars and check the bars and seal remain. Operate the controls with an empty hand. Check that the lamp at local (33,6,14) lights. Using the solved bars empty-handed still leaves the gate in place.

Stand at local (31.5,3,14.5), yaw −90°, pitch 15.64°. In all three runs the crosshair first hit the iron bars at (33,4,14). Using the compass there opened the gate and powered the outlet at (38,4,19). At the same aim, the next target was the intact Survey Vault at (35,3,14). A separate use changed the seal to a `lootr:lootr_barrel`. Leave the barrel unopened. The links give the tick interval of each capture.

| Template | Y | Controls in local coordinates | Solved bars | Exposed seal | Barrel |
|---|---:|---|---|---|---|
| Tide Pump | 200 | Levers at (16,2,3) and (17,2,25) | [9759–9774](tide_pump-bars.png) | [9844–9851](tide_pump-open.png) | [9908–9932](tide_pump-release.png) |
| Relay Archive | 220 | Buttons at Y 2, Z 2 with X 16 → 13 → 19 | [10549–10559](relay_archive-bars.png) | [10653–10672](relay_archive-open.png) | [10776–10795](relay_archive-release.png) |
| Lost Foundry | 240 | Lever at (16,2,4) from its west side | [12914–12935](lost_foundry-bars.png) | [13056–13074](lost_foundry-open.png) | [13183–13206](lost_foundry-release.png) |

[Peaceful arena GameTests](../../../coppermine/src/testmod/java/dev/zythis/coppermine/DungeonPeacefulArenaGameTests.java) also cover rotations, permissions, obstruction, difficulty, compass choice and repeated use.

The authored gate and outlet can span chunk boundaries. As for combat victory, the room applies those effects once at its authored positions. The bar interaction checks the clicked block and the seal. It does not change the general policy for automatic room effects or introduce a migration. The run does not establish natural placement, arbitrary private builds across claim boundaries or multiplayer loot shares.
