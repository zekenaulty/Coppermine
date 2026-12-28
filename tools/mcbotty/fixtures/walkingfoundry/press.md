# One ingot on the moving deck

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8136931097) · [Measured run](../../../../docs/evidence/walking-press-613/)

Use the [dedicated server setup](README.md#reproduce) in a **new** disposable flat world. Keep Create 6.0.10 and the locked release pair. Use one connected non-op Survival builder, no mobs, empty inventories and no loose items. The press trial is one outbound job per world. Every action below needs a fresh player command. There is no motor, passenger support, cutting or production registration.

## Choose the path before loading

Build the 5 × 4 × 5 deck with temporary supports. Use two lodestones at (9, −60, 7) and (25, −60, 7). Leave the space below the deck, its roof clearance and the track through x=29 empty after building. Keep lookouts at z≤5 or z≥13. Stand within 48 blocks with the full course loaded and unclaimed.

Read each row west to east starting at (9, −58, 7). Use spruce planks for `·`, air for `_`, gold for `G`, green concrete for `+`, white concrete for `=`, waxed copper for `P` and red concrete for `R`. The post bases `I` and `M` are spruce too.

| z | Straight | Bent |
| --- | --- | --- |
| 7 | `G+···` | `G+···` |
| 8 | `·=···` | `·=···` |
| 9 | `IP__·` | `IP==·` |
| 10 | `·=M_·` | `·_M=·` |
| 11 | `·R·_·` | `·_·R·` |

Above I stack three iron blocks. Extend the top one east with a fourth block, the moving head over P. Above M stack orange concrete, white wool, orange concrete. The lowered head must still touch a connected assembly.

Try `/walk719 survey 9 -58 7` with no frames present. It reports Straight and leaves the selection unbound. Mine the last two colored tiles, collect them, lay the bend around M, remove temporary supports and survey again. It should now report Bent. The command has no exit argument. The pilot supports these two drawings.

## Install the open trays

On shore build two-high stone supports at x,z of (10,6), (22,12) and (24,12) with top blocks at y=−58. The traveling frame starts over the green tile. Use the server console in the Overworld for these four setup commands. The fixed frames each have one real item slot. The case-sensitive tags let the independent reader find them.

```text
summon glow_item_frame 10.5 -56.96875 6.5 {TileX:10,TileY:-57,TileZ:6,Facing:1b,Fixed:1b,Tags:["Feed"],Item:{id:"minecraft:copper_ingot",count:1}}
summon glow_item_frame 10.5 -56.96875 7.5 {TileX:10,TileY:-57,TileZ:7,Facing:1b,Fixed:1b,Tags:["Carrier"]}
summon glow_item_frame 22.5 -56.96875 12.5 {TileX:22,TileY:-57,TileZ:12,Facing:1b,Fixed:1b,Tags:["Straight"]}
summon glow_item_frame 24.5 -56.96875 12.5 {TileX:24,TileY:-57,TileZ:12,Facing:1b,Fixed:1b,Tags:["Bent"]}
```

Temporarily attach one spruce block to the raised head at (10, −55, 8). Try `/walk719 line 9 -58 7`. It should refuse a disconnected selection and leave the ingot on the feed. Remove just the test block and bind with the same command. Use `/walk719 status` to inspect the receipt at any point.

## Operate one action at a time

Use `/walk719 advance` for each action, stopping between them. The first command transfers the ingot onto the deck. Now plug the selected receiver from the console.

```text
item replace entity @e[type=glow_item_frame,tag=Bent,limit=1] container.0 with emerald
```

| Advances since binding | Eastward pose | Phase | What to check |
| --- | ---: | --- | --- |
| 0 | 0 | READY | Feed has exactly one plain copper ingot |
| 1 | 0 | INGOT | Feed empties. Rebinding and automatic travel refuse |
| 2–3 | 1–2 | INGOT | Ingot moves south relative to the mast and reaches P |
| 4 | 2 | DOWN | The head drops. Create's live pressing recipe replaces the ingot with a sheet |
| 5 | 2 | PRESSED | The head rises over the same sheet |
| 6–15 | 3–12 | PRESSED | Sheet turns the corner and waits at R. Pass the unused outlet at +10 |
| Extra attempts while plugged | 12 | PRESSED | Full receiver. No change |
| 16 after clearing | 12 | DELIVERED | Chosen shore tray holds the only sheet |
| 17–20 | 13–16 | DELIVERED | Deck leaves empty. Further advances refuse |

Read the stationary world from the checkout root, using the instance directory as `world`. Substitute the expected pose and phase above. Include `--plug` only while the emerald is present. This reads vanilla state, then compares the pilot's status. Use the UUID digest to compare identity across all observations.

```sh
trial=tools/mcbotty/fixtures/walkingfoundry
python3 "$trial/observe_press.py" "$world" 12 PRESSED --plug
```

At the full outlet disconnect, check zero players, issue `stop`, wait for the launcher to exit successfully and read the saved files. Do not prepare again. Restart with the same jar and player. Recheck before issuing any advance. Expect another blocked attempt.

```sh
python3 "$trial/verify_press.py" "$world" WAIT > wait.json
```

Remove only the plug with the same console command using `with air`. Test Adventure mode and restore Survival. With both receivers empty, exchange their positions temporarily using the console. For example, move Bent to x=23 with the command below, then Straight to x=24 and Bent to x=22, changing both TileX and Pos. Expect a hold when missing and another when swapped. Reverse the sequence and verify identities before advancing.

```text
data merge entity @e[type=glow_item_frame,tag=Bent,limit=1] {TileX:23,Pos:[23.5d,-56.96875d,12.5d]}
```

Advance through delivery and departure. At +16 disconnect and stop as before. Check DONE while stopped. Restart again and read the world before and after retrying.

```sh
python3 "$trial/verify_press.py" "$world" DONE --previous wait.json
# After the restart, before and after the retry
python3 "$trial/observe_press.py" "$world" 16 DELIVERED
```

The saved phase describes the expected stack and completed actions. It cannot issue a replacement. A missing tray, unreadable receipt, mismatched world or unexpected product is a reason to stop and inspect. The reader needs English responses and the exact bent drawing. Clean restarts give no guarantee of atomic saves during a crash.
