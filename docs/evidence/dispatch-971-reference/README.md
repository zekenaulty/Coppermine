# One neighbor, two filters · #971

Directed disposable Survival checks. Keep separate from first encounters. The new thumbnails and paste preview follow [the acceptance check](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8275263103). Only game captures and readings are included. The [original controls](../dispatch-971-conduit/README.md) and [independent observation](https://github.com/zekenaulty/Coppermine/issues/971#issuecomment-8275371489) remain on their respective builds.

## Read the selected face and change one sample

| Window | Before | Change Send channel | Take after reopening | Paste preview |
| --- | --- | --- | --- | --- |
| 960 × 720, scale 3 | [Copper](framesref5c/before.png) | [Sheet](framesref5c/send.png) | [Iron](framesref5c/reTake.png) | [West](framesref5c/preview.png) |
| 1280 × 720, scale 2 | [Copper](framesref5w/before.png) | [Sheet](framesref5w/send.png) | [Iron](framesref5w/reTake.png) | [West](framesref5w/preview.png) |

Use a new disposable single-player world. Commands staged platforms, positions, empty barrels west and east of (0,81,0), the central conduit, Omni-Tool and hotbar. McBotty used regular client actions for all port changes. Read settings and contents with `data get block` after closing. No inventory contents were used up by sampling.

1. Choose West. Turn both directions on. Sample a copper ingot on Take and a copper sheet on Send, both in slot one. Use inventory clicks on compact, a JEI drag onto Send on wide. Copy the one-face Items settings to the tool.
2. From Send, open Take filter, select the occupied slot, click an iron ingot. Those three clicks change only the Take sample. Choose Send filter, change the Send channel from 1 to 2 and return to Take. Zero wrong filter changes in these directed steps. Close, reopen and select West. Inspect both filters. The numbered channels and their samples survive.
3. Preview Paste, choose Back. Preview again and use Escape. Compare the saved `changed` and `cancel` readings. Both show the same ports, inventory and barrel contents.
4. On East enable both directions on 1. Take sheets and Send iron. Stage 17 copper at West slot 1, four sheets at East slot 4, then seven iron at West slot 0. Seven iron reach East. [The sheet leg waits](framesref5c/wrong.png) with mismatched numbers. [Change East Take to 2](framesref5c/corrected.png) and four sheets move to West. The copper never moves. An earlier discarded fixture wrote sheets to an incoming iron slot after loading the iron. These two captures use separate slots and load the iron last.
5. On West, [apply the saved copy](framesref5c/pasted.png). Take returns to copper and Send to channel 1. No stock changes. The Omni-Tool applies both directions and eligible face rules. Filter sampling remains directional.
6. With West selected, [copy water](framesref5c/fluid.png) from a bucket on Fluids. Inspect [Energy](framesref5c/energy.png), then enable both [Signal](framesref5c/signal.png) switches and turn them off. Return to [Items](framesref5c/items.png). These check display and settings only. The barrel does not demonstrate fluid, FE or signal transfer.

## Press and shared barrel

The press leg uses a staged Depot at (5,81,6), press two above it and a shared barrel at (6,81,6). Place conduits immediately south of the stores. Set the [barrel](framesref5c/press6.png) and [Depot](framesref5c/press5.png) north arms to opposite Take and Send samples. Channel 1 feeds copper ingots, 2 returns sheets. [Wide barrel](framesref5w/press6.png) and [wide Depot](framesref5w/press5.png) show the same pair.

Supply two copper ingots, one sheet and five iron. In the earlier wide control, the staged motor initially read zero RPM. Two ingots waited on the Depot. Replacing only the staged motor with a west-facing Creative Motor ran the press at 16 RPM magnitude. Compare [the stopped press](framesref5w/stop-control.json) and [the restart](framesref5w/resume-control.json). The two final sessions used the working motor from the start. The wide session finished with three sheets including the staged one, five iron and an empty Depot. On compact the [first reading](framesref5c/press-state.json) at about ten seconds showed only two sheets. Reopening the same disposable world without adding stock or changing settings [showed three](framesref5c/settled-state.json), five iron, empty Depot and unchanged filter settings and inventory. The Depot extraction cursor advanced from 1 to 2. The exact time of arrival is unknown. This does not establish that reopening is necessary. This is a working workshop leg, separate from the commissioned building and a Survival progression run.

## Builds and receipts

- [1f3117f3](https://github.com/zekenaulty/Coppermine/commit/1f3117f3d354f958ee4d58b62955bdae5f1d9420) on landed #973, compact and wide, local release jar `f57c8927d739e9de688803c4be3d77f253a4cc48522040d77472b348532875b6`.
- On 25fb36ec the wide client failed while switching from a populated item filter to Fluids. The old thumbnail index could be used on an empty fluid before the next widget refresh. The trace reached `TextureAtlas.getSprite` via `ConduitScreen.fluid` and `FilterButton.renderWidget`. On the corrected build the renderer looks up the current sample at draw time. After staging both domains, cycle through Fluids, Energy, Signal and Items five more times. [Compact](framesref5c/cycled.png) and [wide](framesref5w/cycled.png) return to West and preserve the readings.
- Earlier wide motor restart control only, local release jar `13babf74790bc292726c2b7f9abfd9d57c8b1fe43f870485fff83464623bf350` before the final skipped-paste tooltip wording and loaded-neighbor check. No claim that the two binaries are identical.
- Run `python3 verify.py` here to compare the JSON readings. The in-game channel numbers start at 1. Saved channel 1 is the orange swatch labeled 2, and the default white channel has no extra field.
