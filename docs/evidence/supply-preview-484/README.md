# Workbench drag previews (#484)

Pick up 11 sand from hotbar slot nine. Hold left over three empty Supplies cells, move off the row without releasing, then return to the third cell and release. The pointer travels left to right. Minecraft sends the cells in set iteration order, so the first reported cell can be any of the three.

## Results

At each GUI scale the baseline disagreed with release on all ten storage drags. Both ordinary Inventory controls matched. The candidate matched **12 of 12 at each scale**, including the destination, displayed quantities and cursor. All 48 trials conserved sand through close and reopen. The server still held 11 on the cursor at every held sample. Nothing reached the placed table or the ground.

| Targets | Button | Release in each build and scale | Carried | Total sand |
| --- | --- | --- | ---: | ---: |
| Three empty cells on either Workbench belt or the lower Belt | Left | One group of 11 | 0 | 11 |
| Same three surfaces | Right | One group of 3 | 8 | 11 |
| Three empty cells with an existing 254 in cell five, upper or lower | Left | Only cell five changes, to 256 | 9 | 265 |
| Two lower Belt cells and hotbar slot two at 62 | Left | One group of 6 and 64 in the hotbar | 3 | 73 |
| Two refinery Supplies cells and hotbar slot two at 62 | Right | One group of 2 and 63 in the hotbar | 8 | 73 |
| Three ordinary Inventory cells | Left | 3 each | 2 | 11 |
| Same Inventory cells | Right | 1 each | 8 | 11 |

[All 48 runs](measurements.csv) give the reported menu slot order, bag and stock counts as one-based `slot=count`, and the cursor at hold, release and reopen. A dash means empty or no difference. The number of items returned to the bag on close equals the carried remainder. All reopened cursors were empty. The paired builds used the same gestures. Compare a preview with its own release since the reported order can change between runs.

### Independent frame check

The fixture operator knew the code. A fresh evaluator saw only the three pairs per randomized label below and [recorded a verdict](verdict.txt) before unsealing. Label B matched in all three pairs. A disagreed in all three. McBotty then identified A as the baseline and B as the candidate. The dim HUD shows the actual hotbar while the open menu projects the drag.

| Sample | Baseline A | Candidate B |
| --- | --- | --- |
| 1 · Upper Supplies, scale 2 | [Held](baseline-upper-left-clear.png) · [Released](baseline-upper-left-release.png) | [Held](candidate-upper-left-clear.png) · [Released](candidate-upper-left-release.png) · [Reopened](candidate-upper-left-reopen.png) |
| 2 · Lower Belt at 254, scale 3 | [Held](baseline-lower-partial-clear.png) · [Released](baseline-lower-partial-release.png) | [Held](candidate-lower-partial-clear.png) · [Released](candidate-lower-partial-release.png) · [Reopened](candidate-lower-partial-reopen.png) |
| 3 · Lower Belt and capped hotbar, scale 2 | [Held](baseline-lower-mixed-clear.png) · [Released](baseline-lower-mixed-release.png) | [Held](candidate-lower-mixed-clear.png) · [Released](candidate-lower-mixed-release.png) |

### Builds and limits

December 26, 2026. Coppermine 0.41.0, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10, MineClient Bridge 1.1.8+drag1. One Survival player, Industry normal, Peaceful, flat seed 250, loopback dedicated server, no added delay. Matching client and server jars at 960 × 720 GUI 2 and 1296 × 960 GUI 3.

| Build | Runtime SHA-256 |
| --- | --- |
| [Baseline 52469897](https://github.com/zekenaulty/Coppermine/commit/52469897ebbf2c4672639c08184dcf0c7221db56) | `98a57891bf49399bf332feae3d8f03cd77bb9b3f7164f0564e6f754e6767ff34` |
| [Candidate 4af270b6](https://github.com/zekenaulty/Coppermine/commit/4af270b680dec7a046df6baabbdcd9897c32a7f7) | `dccf2be39c9aa8079941a3e5852c6065f35e759cc25c1330657c29b59f85332d` |

Upper uses a two-page Project Table belt, refinery uses a four-page refinery belt, and lower uses the Belt tab of a separate placed Project Table. The player stands north of the table with empty hands before opening it. Each drag uses one press, five movements with no modifiers and one release. These measurements cover plain sand and stable targets. A concurrent change can alter what the server accepts after the held frame. This run makes no timing or first-impression claim.

## Reproduction

Use [McBotty](../../../tools/mcbotty/README.md) with the screen-hold bridge and matching release jars. Launch the client with `-Dcopperline.traceInventory=true` to capture the actual slot order. Join one named Survival client to its own disposable flat server. Reserve air or an empty Project Table at `0 -60 3`. Each trial clears that player's inventory and replaces the worn belt. Use the default font and textures.

```sh
python3 tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME --evidence DIR --cases left right
python3 tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME --evidence DIR/partial --views upper lower --cases partial
python3 tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME --evidence DIR/lower --views lower --cases mixed
python3 tools/mcbotty/scenarios/supply_preview.py --client runs/qa-client-NAME --server runs/qa-server-NAME --evidence DIR/refinery --views refinery --cases mixed-right
python3 tools/mcbotty/scenarios/supply_preview.py --compare --evidence DIR
```

Use a fresh directory per build and scale. Read the held frame, the clear frame with the pointer parked above the row and the button still down, then release and reopen. The optional Pillow comparison checks the opaque centre of each sand icon and the shape of the white or yellow digits in the clear and release frames. An initial exact comparison also flagged a small parchment colour change behind the empty pointer on a scale 2 left drag across the lower Belt. The checker now ignores low-contrast backgrounds and selection tint. Replaying all frames retained all 20 original storage discrepancies and all four passing controls. This check is specific to this fixture and does not read arbitrary item counts.

At open, pickup, hold, release, close and reopen, count the player's bag, carried stack, belt stock, nearby drops and placed table on the dedicated server. Count each stock quantity once. Its type exemplar contributes zero. The zero-removal sand count minus bag sand gives the carried amount. The bridge reports a representative stack of at most 64 for an upper group. Its 256-slot snapshot ends before the lower Belt, so check those cells against stock and the pictures.
