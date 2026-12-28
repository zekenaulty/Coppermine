# One ingot went around the mast

[Assignment](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8136931097) · [Acceptance counts](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8120914577) · [Replay](../../../tools/mcbotty/fixtures/walkingfoundry/press.md) · [Earlier inert deck](../walking-foundry-719/)

**One stroke, one sheet, one delivery.** The emerald blocked the chosen shore tray. The sheet waited on the red tile through a normal restart. The same empty deck moved four blocks farther east after delivery. A second restart and retry left the only sheet on the chosen shore tray.

| Full, including first restart | After handoff | Departure, second restart and retry |
| --- | --- | --- |
| [![Sheet aboard, emerald ashore](18-full.png)](18-full.png) | [![Empty deck slot beside the sheet](21-handed-off.png)](21-handed-off.png) | [![Sheet at rest while the deck is farther east](25-away.png)](25-away.png) |

The nearer stone post holds the selected receiver. The post to its left is the old outlet. The far post is the feed. The sheet passed beside the old outlet at +10 and waited at +12, on the last tray of the moving build.

## What the builder changed

One non-operator in Survival built a [straight path](c-straight.png), mined the last two tiles, collected both drops and used them with two more white tiles to [turn around the striped mast](d-bend.png). The 32 placements and two breaks left 30 connected blocks. [Construction record](building.jsonl) gives server ticks, stances and supports for placements. The server reported each route before binding. No item had been admitted.

Each placement used the client use key with verified crosshair and one item. The server staged the floor, markers, supports, perches, player stances, construction items and four fixed glow frames. Temporary supports came out before binding. It also cleared starting equipment and the spent pickaxe, inserted and removed the emerald, and staged the refusal controls. The player issued all movement commands from shore. The test used a fresh flat world, seed 719613, peaceful difficulty, no mob spawning and no progression prerequisite.

| On the feed | After intake | One block east and one tile along the deck |
| --- | --- | --- |
| [![One ingot on stone](02-bound.png)](02-bound.png) | [![Ingot on green tile](03-intake.png)](03-intake.png) | [![Ingot on white tile](04-relative.png)](04-relative.png) |

| Before pressing | Head down | Head up | Sheet turning at x=16 |
| --- | --- | --- | --- |
| [![Ingot at press](05-pad.png)](05-pad.png) | [![One stroke](06-down.png)](06-down.png) | [![One sheet](07-pressed.png)](07-pressed.png) | [![Sheet on the bend](09-across.png)](09-across.png) |

## Counts and controls

| Checkpoint | Ingot | Sheet on deck | Sheet on chosen tray | Sheet on old tray | Emerald | Strokes | Deliveries |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Feed before intake | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| Plug after intake | 1 | 0 | 0 | 0 | 1 | 0 | 0 |
| Head down and up | 0 | 1 | 0 | 0 | 1 | 1 | 0 |
| Full, stopped, reopened and retried | 0 | 1 | 0 | 0 | 1 | 1 | 0 |
| Plug removed, receiver identities swapped | 0 | 1 | 0 | 0 | 0 | 1 | 0 |
| Original receiver restored, then handoff | 0 | 0 | 1 | 0 | 0 | 1 | 1 |
| Departed, stopped, reopened and retried | 0 | 0 | 1 | 0 | 0 | 1 | 1 |

- [38 player commands](commands.jsonl) include two surveys, one successful bind, 20 advances and 15 refusals. Each row gives server ticks before and after and the client chat reply.
- Before binding, an extra spruce block connected only through the raised head. Lowering would have detached it. Binding refused before touching the ingot. Removed just that block.
- Occupied rebind and automatic travel refused. At +1, substituting orange for red at (13, −58, 11) left the ingot in place twice. The first probe expected a broken path message. The actual refusal was an extra route tile because the remaining bend no longer led to a red exit. Restored red before advancing.
- Full held twice before shutdown and once after reopening. With the plug removed, Adventure mode, an absent receiver and swapped empty receivers each held +12. The original two receiver identities and permission were restored before advancing. After departure, a retry refused. After reopening, another retry, reverse and rebind all refused.
- [34 live observations](live.jsonl) check all four identities and stack locations, 638 block positions per observation, empty player and ender inventories, and absence of loaded drops. [Reader](../../../tools/mcbotty/fixtures/walkingfoundry/observe_press.py) compares these with the report. The phase supplies expected stroke and delivery counts. The changed stacks and the moving iron head independently show when they occurred.
- [Saved observations](saved.json) cover the one player, including nested data, all allocated entity and block regions across dimensions, every block entity and the receipt. [Stopped reader](../../../tools/mcbotty/fixtures/walkingfoundry/verify_press.py) checks offsets, pose, all members and the sole owner and holder set. The first read rejected zero-byte Minecraft region placeholders. The corrected reader skips only empty files and still rejects short nonempty headers. No save was changed for this correction.
- [Frame ticks and SHA-256](frames.csv) identify every cited capture with the menu closed. The blocked frame repeated byte for byte on rejoin before any advance. The departure frame also repeated after the second restart and after the retry. Identical PNGs share one file.

| Stop after disconnect | Level time | Chunk (0, 0) | Chunk (1, 0) | Block chunks | Entity chunks |
| --- | ---: | ---: | ---: | ---: | ---: |
| WAIT | 5815 | 5815 | 5815 | 10,084 | 147 |
| DONE | 7107 | 5818 | 7059 | 10,613 | 147 |
| Final retry | 7716 | 7312 | 7111 | 10,613 | 147 |

Each stop followed zero connected players and returned exit 0 before reading files. The release client exited 0. The isolated input bridge logged a shutdown timeout after Quit Game. Audio was unavailable. Neither supplied the counts.

## Scope and build

- Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, Java 21. [Release base](https://github.com/zekenaulty/Coppermine/commit/93dbd3df52da904ec117941215fc1353ebfea7da) on the McBotty client and loopback server, jar SHA-256 `a938f95bf1b1cb15705dcb81bbbf47f059161c79df0919eb4e7a5a227bd976cd`.
- [Server-only pilot](https://github.com/zekenaulty/Coppermine/commit/4af1c04a7b8d8b5feaea54f837693b628bdc70a4) SHA-256 `63c5538128d1e36f6743b1ac16f48e56b181a68a23c45caa77e1a089b5c73ecc` for the whole copper run. [Readers](https://github.com/zekenaulty/Coppermine/commit/994471257499ce62585a913eb811ce3130e79164). An earlier [inert smoke check](https://github.com/zekenaulty/Coppermine/issues/613#issuecomment-8137183388) ran separately.
- The manual downstroke uses the live Create pressing recipe. The press has no kinetic network. Fixed vanilla frames hold actual stacks. Normal pickup from the shore tray, arbitrary inventory adapters, more than one job, a loaded straight run, passengers, cutting, production and crash recovery remain untested. The result covers two clean restarts and one player in this bounded trial.
