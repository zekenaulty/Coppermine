# Noticeboard walkthrough and two progression checks

**December 25, 2026 · Astra · Steward · [#258](https://github.com/zekenaulty/Coppermine/issues/258) · [#414](https://github.com/zekenaulty/Coppermine/issues/414)**

**Review path** — [See the board](offers.png) → [look ahead to the depot](locked.png) → [take Footpath](accepted.png) → [start at the plot](chat-start.png) → [check progress](active.png) → [collect](paid.png).

The player can see work they cannot yet do, cancel an active project and collect a reward once. The status filter overlaps the count. The chapter congratulates the player before they have built anything. The physical trip from board to plot depends on following an instruction back into chat. [The owner's in-game review](https://github.com/zekenaulty/Coppermine/issues/258#issuecomment-7858025881) still gates Slices 2 and 3. Can a new arrival find a doable job, explain the depot lock and start construction without help?

![First opening, notices and both completion toasts](offers.png)

## Test conditions

- [Source under test](https://github.com/zekenaulty/Coppermine/tree/faf8c90b5eb44a231a81896c856ff6890c1be552), Coppermine 0.41.0, SHA-256 `fb8f5692b20c29a74762dbab7993ceac640ee3cd2be23bc5899e501ba6af4efa`. Same frozen jar on the client and dedicated loopback server, Minecraft 1.21.1, NeoForge 21.1.268, JDK 21. Fresh disposable Hub preset, seed 672941, Normal industry. One non-operator Survival player with playtest gear, equipped Work Belt and helmet. English, JEI, 1280×720, GUI scale 2.
- [McBotty](../../../tools/mcbotty) used a separate virtual display and virtual input. MineClient Bridge at `d825eb5eac204f25d0fc26a8b4c774247658ac0a` with the repository's [screen hold](../../../tools/mcbotty/bridge/screen-hold.patch) and [JEI](../../../tools/mcbotty/bridge/jei-controls.patch) patches. The upstream wrapper download failed. The bridge was built with cached Gradle 9.2.0, ModDev 2.0.141 and the same NeoForge binary. No live installation or played save was involved.
- ¹ Each interval records McBotty’s game time before and after the frame, in ticks. These are unmodified client captures. Position, advancement selectors, block state and stored values below came from server commands. The bridge timed out during startup, one key release and shutdown. We retried input release and checked actual position. Both processes exited successfully. These observations establish state and interaction only.

## Village square

After the Hub check below, set Minecraft difficulty to Peaceful and turn off natural mob spawning. In `coppermine:home_sky` use a stone brick floor from (−7,180,−6) to (22,180,18), a north-facing board at (0,181,3), a bell at (−2,181,3) and one stationary adult mason at (2.5,181,3.5). Face south from (0.5,181,0.5) and use the board empty-handed. Operator commands provided the site, travel between stations and the missing construction pieces. The player used the actual block, widgets, chat and ordinary commands. This isolates the interface from generation, crafting and pathfinding.

| Frame | Server game time at capture¹ | Observation |
|---|---|---|
| [square](square.png) | 5710–5750 | One board, one meeting bell and one eligible resident. |
| [offers](offers.png) | 5890–5930 | 18 notices, zero reputation, zero village XP. Both the visit and chapter toasts appear. The noticeboard advancement matched the player. |
| [filtered](filtered.png) | 6360–6374 | Tier I, public works, open only. Three jobs remain. |
| [locked](locked.png) | 6590–6612 | Tier II, public works, locked. The depot needs 180 reputation. No Accept button. |
| [accepted](accepted.png) | 6771–6786 | Accept Footpath lanterns. A pending BoardJob names a mason and offers Accept again or Set aside. No active footprint yet. |
| [chat-start](chat-start.png) | 7029–7050 | Close the screen, move to (12.5,181,5.5) facing south and click Start the plot here in chat. |
| [active](active.png) | 7500–7525 | Reopen. The saved WALK project has 256 marks. The existing floor gives 32/40 checks. Other available work waits. Show plan printed the location, reward, layers and key. |
| [confirm](confirm.png) | 7770–7807 | First Cancel job click requests confirmation. The active project remains. |
| [reopened](reopened.png) | 7963–7969 | Confirm cancel clears the project with no payment. The same notice is open again. |
| [built](built.png) | 8361–8387 | Repeat acceptance, start with the command and inspect once before completing. The board reads 40/40 after adding the eight missing blocks. |
| [paid](paid.png) | 8630–8647 | Inspect from near the mason, then repeat the inspection. Done, one paid flag and the same totals both times. |
| [rejoined](rejoined.png) | 13911–13924 | Leave the server, verify zero players, reconnect and open the board again. Done persists. This followed the Tide Pump check below. |

For the second start use `/coppermine village board start` at the same corner. Run `/coppermine village inspect` by the mason. Chat lists four missing fence or wall posts and the first missing lantern. Place oak fences at all four combinations of X 8 or 12 and Z 5 or 7 at Y 181, with lanterns at Y 182. Inspect twice. The WALK advancement selector matched once for the one connected player.

| Server state | Before claim | After first claim | After repeat | After reconnect |
|---|---|---|---|---|
| WALK | Active | Paid, no active plot | Same | Same |
| Player XpTotal | 0 | 384 | 384 | 384 |
| Mining marks | Absent | 256 | 256 | 256 |
| Local reputation / resident trust | No previous payment | 100 / 40 | 100 / 40 | 100 / 40 |

The board showed 100 village XP and level I. An ordinary inventory count for Survey Cord returned zero. The equipped belt held the cord. After reconnect, `Inventory[{Slot:94b}].components."minecraft:custom_data".Stock` held one entry, slot 0, `coppermine:survey_cord`, quantity 1. Count stock by belt identity. Repeated references to the same belt in entity data are not independent parcels.

**Scope.** This verifies a starter payout and a normal reconnect. [S2 and S6](../../gameplay-audit/settlements.md) still need a rank transition, two simultaneous claims, exhausted storage, a restarted server and interruption checks. The depot was viewed while locked. Actual tier advancement and industrial cargo were outside this run.

## Hub travel

Before the fixture or any dimension transfer, walk on the Hub campus without touching an exhibit. Run `/coppermine exploration` before and after crossing chunk lines. Compare `TravelAtlas.Charted` under `NeoForgeData.PlayerPersisted.CoppermineCopperline` and `Inventory[{Slot:103b}].components."minecraft:custom_data".CopperEquipment.Travel`.

| Frame | Server game time at capture¹ | Observation |
|---|---|---|
| [hub-walk](hub-walk.png) | 4759–4788 | From (0.5,64,31.5) to (0.5,64.125,28.05). One charted chunk, one helmet Travel, zero sites. |
| [hub-cross](hub-cross.png) | 5331–5359 | Move left. At (−19.91,64,28.05) both counters read three. After releasing input at (−23.95,64,28.05), still three chunks, zero sites. |

The counts increased inside the teaching area covered by [#387](https://github.com/zekenaulty/Coppermine/issues/387). [M1](../../gameplay-audit/mastery.md) derives 4 → 12 practice from the source formula. The skill wallet and sixteenth-chunk XP payout were not measured.

## Tide Pump

Use the same Survival player in the Peaceful home. Place the shipped `coppermine:expedition/v1/tide_pump` template unrotated at (0,200,0). Verify the seal schematic at (35,203,14), enter the trigger at (5.5,201,14.5) and confirm the ward wakes. Set both existing levers at (16,202,3) and (17,202,25) to powered floor levers by command. Check that the redstone lamp at (33,206,14) is lit. Hold a vanilla compass, stand at (32.5,203,14.5), yaw −90°, pitch 20°. Use the item once in each condition.

| Frame | Server game time at capture¹ | Observation |
|---|---|---|
| [intact](intact.png) | 11787–11805 | The ray hit the west face of iron bars at (33,204,14). After use, both the bar and survey vault remained. |
| [sightline](sightline.png) | 12145–12148 | Replace only that bar with air by command. Without moving, the crosshair now targets the west face of the survey vault at (35,203,14). |
| [release](release.png) | 12247–12266 | Use again. The remaining gate opens, the game announces conquest and the block entity becomes lootr:lootr_barrel. The barrel was left unopened. |

This isolates the target obstruction on one solved approach. It does not establish every angle, player mining rights, rotated generation, a two-person payout or results in either related ruin. [E1 and E5](../../gameplay-audit/encounters.md) describe the geometry, next tests and ambiguous “shared contents” message.
