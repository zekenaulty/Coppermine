# Unequipping a belt from an open workstation

December 14, 2026. Hotfix tracked in [#96](https://github.com/zekenaulty/Coppermine/issues/96).

## Behavior

Picking up the worn Work Belt onto an empty cursor now follows the screen's actual host:

- From the belt's own supplies, fitted Project Table, or portable refinery, the game opens the ordinary
  Minecraft inventory with the removed belt still on the cursor.
- At an independent placed Project Table or refinery, the same station menu stays open. The lower
  section returns to ordinary player inventory, its complete control layout is rebuilt, and the Belt
  button disappears while no belt is worn.

The cursor holds the removed belt and its saved contents, modules and workshop state. Native armor and
Curios pickup validation still applies, including restrictions that prevent unequipping an item.
The operation requires the current owner, menu and empty cursor; an unrelated station is not opened to
complete it. Delayed actions recheck their original menu and cursor rather than acting on a replacement.

## Transaction and screen boundaries

The live belt workshop flushes before native extraction and retires its old session afterward. A
portable-host close is deferred until the originating native click handler finishes its bookkeeping.
Native server cleanup then runs with that cursor temporarily detached, the same removed belt is placed
on the ordinary inventory cursor, and a full inventory synchronization precedes the client transition.

The native Close packet and the custom inventory-open payload travel together in a bundle. This keeps
the close and reopen in one client dispatch, preventing an intermediate world-screen tick from clearing
an existing inventory-return visit. The client accepts the handoff only for the expected closed station
and an already synchronized belt cursor; it does not send another close or construct another belt.

Placed stations use the native widget rebuild path, which reruns screen initialization without calling
menu removal or touching its cursor. Separate equipment and menu-data updates can each refresh the view.
Minecraft's container-screen constructor already guards its initial mouse release; this hotfix does not
claim that vanilla lacked that protection.

## Verification status

**All 19 selected native GameTests passed:** six new transition cases and thirteen existing
embedded-inventory cases. [native-tests.json](native-tests.json) records the exact methods, commands,
outcomes and native log excerpts; [source.json](source.json) pins the implementation tested in that run.

The [client receipt](client-receipt.json) records ten native integrated-client captures across two
scenarios, with input events, both sides of the cursor, menu identities, widgets and complete belt
serialization. At the placed Project Table, mouse press and release leave the belt on the cursor while
the same menu stays open and the lower section becomes player inventory. Its Belt button disappears,
then returns after storing and re-equipping the belt. The pinned table and its stock remain unchanged.

![Placed Project Table after releasing the removed belt onto the cursor](placed-table-unequipped.webp)

Pressing E with the fitted belt opens its Project Table. Picking up that belt opens vanilla inventory
while the mouse is still held, and releasing the mouse leaves it on the cursor. After storing it,
saving and quitting, reopening the same world and pressing E, its complete serialized item, player
inventory and accessories match their saved readbacks. The belt retains 75,000 iron ingots, 91 diamonds,
128 planks, nine crafters, the Toolmaking and Mechanical Crafting modules, and its refinery state. Each
scenario preserves its own exact serialized belt through every step; neither produces nearby drops.

![Vanilla inventory after releasing the belt removed from its own Project Table](portable-belt-unequipped.webp)

Both screenshots are unscaled 1280×800 lossless WebP conversions; decoded pixels match the original
captures. The receipt distinguishes recorded in-world input from the operator-observed save-and-quit,
world-reopen and experimental-world acknowledgment steps outside that recorder's scope.

The [release receipt](release-build.json) records a successful ordinary release-profile clean build,
the JAR identity and the absence of testmod classes in its package. The tested source hashes still
match. This is focused native integrated-client verification and release-build qualification, not a
full repository suite, extended multiplayer qualification, packaged-JAR launch or installation into
the player's instance.

## Development integration note

The concurrent station-consolidation work changes navigation and removes duplicate views of a host
belt's supplies. Its `hostSuppliesVisible()` rule must compose with this hotfix's no-worn-belt rule:
show the lower Belt button only when a belt exists **and** its supplies are not already displayed above.
Storage admission and transfer-dock routing remain owned by that separate workstream. This note is an
integration boundary, not an additional player step or a claim that the other branch has merged.
