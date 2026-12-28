# [#484](https://github.com/zekenaulty/Coppermine/issues/484) · Remapping both Workbench keys

[Dispatch](https://github.com/zekenaulty/Coppermine/issues/723#issuecomment-8145210355) · [Claim](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8145513945) · [Records](records) · [Replay](bindings.py) · [Offline check](verify.py)

**Changing Crafting grid and Belt storage in Key Binds worked on the worn Work Belt and the placed Project Table.** Both settings survived a full client and server restart. Resetting the first row left the other custom key in place. Once both were reset, the new keys stopped transferring items. All six visits ended with the same eight granite back in the hotbar.

## What this adds

| Evidence | Coverage |
| --- | --- |
| [#482 decision](https://github.com/zekenaulty/Coppermine/issues/482#issuecomment-7998365504) and [client checks](../../../belt-store-binding-482/README.md) | The player replaces Ctrl (Cmd on macOS). Shift remains required. Stopped options covered Alt, obsolete Ctrl, single and matching stores, a disabled Shift binding and default restoration. [Later checks](https://github.com/zekenaulty/Coppermine/issues/482#issuecomment-7999473462) include worn access and component matching. |
| [#484 observations N70–75](../../../belt-blind-play-484/README.md#L152-L164) | Actual Key Binds change to H, previous gesture, help and Reset. The missing grid row was observed before #535. |
| [#414](https://github.com/zekenaulty/Coppermine/issues/414#issuecomment-8091044435) and [plain held and worn belts](https://github.com/zekenaulty/Coppermine/issues/484#issuecomment-8091041151) | Real Insert remap, restart, individual Reset, single and matching stores with 140 items. Neither belt had a fitted Workbench. |
| [#535](../../../grid-keys-535/README.md) and [its setup](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/tools/mcbotty/scenarios/grid_keys.py#L1-L13) | Shared Alt or Y with default storage, one and whole stack, obsolete Alt and alternate grid exit. The keys were set before launch. [The current rule](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/docs/belt-workshop.md#L220-L222) ties that exit to Belt storage, superseding the original fixed Ctrl example. |
| This check | Both rows changed in the UI on one running profile. Test the two directions separately through restart and Reset, with both hosts present. |

## Controls and hints

From Escape → Options → Controls → Key Binds, filter each row, click the current button and press the new key. Leave via Done three times, then Back to Game. Repeat after restart using the individual Reset buttons.

| Action | Live Crafting grid | Live Belt storage | Saved pair at sample |
| --- | --- | --- | --- |
| [Start](records/keys-initial.json) | [Left Alt](records/grid-default.png) | [Left Control](records/store-default.png) | Alt, Ctrl |
| [Set grid](records/keys-grid-set.json) | [Insert](records/grid-set.png) | Left Control | Insert, Ctrl |
| [Set storage](records/keys-both-set.json) | Insert | [Home](records/store-set.png) | Insert, Home |
| [Restart both](records/keys-restarted.json) | Insert | Home | Insert, Home |
| [Reset grid](records/keys-grid-reset.json) | [Left Alt](records/grid-reset.png) | Home | Insert, Home |
| [Reset storage](records/keys-both-reset.json) | Left Alt | [Left Control](records/store-reset.png) | Insert, Home |
| [After Done and both visits](records/keys-after-done.json) | Left Alt | Left Control | Alt, Ctrl |

The two resets were live while Key Binds was open. The file still showed the custom keys at both intermediate samples. The [last stopped read](records/c-stopped.json) confirms the defaults. Only these two physical key assignments changed among 180 live mappings. Insert and Home were free. The default physical keys also occur on Create and FTB Ultimine (Alt) and Create and Sprint (Ctrl). A shared key by itself does not establish interference across contexts.

Shift-hover after restart named [Insert, Home+Shift and matching storage on the belt](records/b-worn-in.png) and [Home+Shift for the alternate drawer destination](records/b-placed-out.png). Reset brought back [Alt, Ctrl+Shift](records/c-worn-in.png) and [Ctrl+Shift on the square](records/c-placed-out.png). The worn stack hints wrapped at scale 3. The labels were readable.

## Where the granite went

Each phase opened the worn one-page Work Belt with its fitted Project Table via inventory (E), then the placed table via Use. The grid was loose, with Inventory selected below. The previous keys were Alt and Ctrl in phases a and b, Insert and Home in c. Grid entry used no Shift. Both storage-key gestures included Shift.

| Record suffix | Action | Player | Cursor | Grid | Open host supplies |
| --- | --- | ---: | ---: | ---: | ---: |
| 01 | Open | 8 | 0 | 0 | 0 |
| 02 | Previous grid key + left | 0 | 8 | 0 | 0 |
| 03 | Replace in same slot | 8 | 0 | 0 | 0 |
| 04 | Current grid key + left | 0 | 0 | 8 | 0 |
| 05 | Previous storage key + Shift + left on square | 8 | 0 | 0 | 0 |
| 06 | Current grid key + right | 7 | 0 | 1 | 0 |
| 07 | Current storage key + Shift + left on square | 7 | 0 | 0 | 1 |
| 08 | Current grid key + left | 0 | 0 | 7 | 1 |
| 09 | Current storage key + Shift + left on square | 0 | 0 | 0 | 8 |
| 10–11 | Ordinary Shift-click from supplies, then close | 8 | 0 | 0 | 0 |

Compare the one-item destination on the [belt](records/step-b-worn-07.json) and [table](records/step-b-placed-07.json). Every sample checked both stores. The other host stayed empty. The first stack used player slot 9 (menu 37). It returned to slot 8 (menu 72) and stayed there between trials. The server's slot 94 mirrored the equipped belt. We checked the mirror and counted the belt once. The records include menu cells, server slots, both grids, quantities, carried item and live cursor count. No item entities appeared within 14 blocks of (0, −60, 0) at the checks.

## Which shortcuts remain fixed

The following is a source check at the tested product revision. The six visits exercised the table above.

* [Belt storage and Crafting grid](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/BeltStoreKey.java#L28-L79) are GUI bindings. Storage requires Shift. Grid entry requires Shift up. Unbound, Shift itself or left mouse disables either. Right mouse is also unavailable as the grid key. Extra Ctrl or Alt can block a gesture. A grid mapping that itself requires Shift would conflict with the no-Shift check if accepted by the settings UI. This combination was not exercised.
* [Single and matching storage](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/TransferDockScreen.java#L27-L79) use a left click on eligible player slots beside belt supplies. Two presses of the same slot under 250 ms select matching. [Grid transfers](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/ProjectTableScreen.java#L444-L480) need an empty cursor. [Pinned patterns and the lower Belt tab](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/ProjectTableMenu.java#L836-L903) change the routing. The matching hint here is visual evidence. The earlier plain-belt check exercised that transfer.
* Shift still selects bulk installation in [Components](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/StationComponentsScreen.java#L50), [Fluids](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/StationFluidsScreen.java#L49) and [the refinery](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/AdvancedWorksClient.java#L103). Shift cycles the [Sort button](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/ProjectTableScreen.java#L122). [Hovered sorting](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/SortShortcut.java#L28-L93) has a separate binding, initially unbound.
* [Find](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/ProjectTableScreen.java#L342-L356) recognizes Ctrl or Super + F over the drawer or while focused with an empty cursor. Escape blurs it. Enter and Shift+Enter navigate results. [Backspace](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/ProjectTableInventoryClient.java#L79-L122) returns from a valid inventory or Curios visit with an empty cursor after higher-priority input. [Worn access](https://github.com/zekenaulty/Coppermine/blob/35b107b0ba1f54a0dd5f387faf5c318379f0a9b0/coppermine/src/main/java/dev/zythis/coppermine/client/BeltInventoryKey.java#L25-L33) intercepts the inventory screen opening. E is the profile's inventory key.

## Recheck

Run `python3 -B verify.py` here with the standard library. The offline check covers 66 settled samples, seven key states and the saves [before restart](records/a-stopped.json) and [after reset](records/c-stopped.json). The live run compared all key assignments and retained just the two settings and overlap lists in these records. Hints are checked from images. Ticks bound each sample and do not measure input latency.

For a live replay follow the isolated [launch notes](../../fluids/README.md#recheck). This was direct dedicated loopback with one Survival player, English, 1280 × 800 at scale 3, Minecraft 1.21.1 and NeoForge 21.1.268. Both sides used Coppermine 0.41.0 SHA-256 `5c51af12f16b7b186615b9704003cd7049649213acb80093075ba37584577baf` from [33b1115b](https://github.com/zekenaulty/Coppermine/commit/33b1115b1133ea83b548fbf44c7ee75191407894). Linked product sources match at 35b107b0. No added delay or observer mod.

1. Use only the marked f250s disposable pair, flat seed 484, free Insert and Home, defaults for both rows, no menu, carried stack or nearby drops and air at (10, −60, 3). Set C, S and fresh OUT as in the launch notes. Include this directory, `../../find`, McBotty and its scenarios on PYTHONPATH. The [replay](bindings.py) uses the guarded [held fixture](../../held/replay.py) and [screen helpers](../../find/search.py).
2. Run `python3 -B bindings.py a`. This replaces the disposable player's inventory and gear once. McBotty uses the actual controls, keyboard and pointer handlers. Only the search filters use direct text input. Commands stage the fixture, aim and read state.
3. Disconnect empty-handed, verify zero online and shut down cleanly with `recovery_stop.stop_and_verify`. After both launchers exit run `python3 -B stopped.py > "$OUT/a-stopped.json"`.
4. Restart the same pair and rejoin. Preserve OUT. Run `python3 -B bindings.py b` then `python3 -B bindings.py c`. In the recorded run the camera pointed up after the last worn visit. Use opened nothing. I checked the cursor, stores and player, restored aim from the same position and ran only the last placed visit. The consolidated replay checks aim before Use.
5. Repeat the shutdown, run `python3 -B stopped.py > "$OUT/c-stopped.json"` then `python3 -B verify.py "$OUT"`. Both shutdowns here released the world lock and both pairs of processes exited zero.

Informed follow-up only. This leaves alternate pointing devices, macOS, a deliberately conflicting custom key and owner feel untested. No changes to shipped settings, bindings, map controls or prior observations.
