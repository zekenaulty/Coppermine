# Portable workshop and equipment UI review

This evidence covers default Work Belt access from the Omni selector, the
belt's shared Project Table supplies and crafting grid, the belt/refinery
navigation, collection filters, maintenance settings, and explicit portable
refinery start/pause controls. It preserves observations from the native
client separately from automated transaction and progression checks.

## Source and verification records

- [Source snapshot](source-snapshot.sha256): the implementation files selected
  for the final integrated validation.
- [Validation record](validation.txt): authoritative commands, results, and
  any remaining validation limitations for the final source.
- [Release record](release.json): the separately built ordinary release JAR
  and its archive checks.
- [Initial native class hashes](native-client-classes.sha256): the compiled
  production classes used for the main visual/navigation/crafting review.
- [Final native class hashes](native-client-final-classes.sha256): the
  production classes used for the focused fluid-control replay after the
  input fix described below. Only `BeltScreen.class` differs between these
  two manifests. Class paths are relative to the compiled output root.

The screenshots do not establish an automated test count, a release build,
or byte identity with a subsequently built JAR. Those claims belong to the
validation and release records.

## Automated verification

The final integrated server log records **600 required GameTests passed** in
1.006 minutes; Gradle completed successfully in 1 minute 35 seconds. The
companion and belt tests exercise actual Equipment result pickup, exact
donor payment, removal of the Toolmaking Module after preview, ownership and
stale-body rejection, preservation of paid storage and pinned grids, and
the golem right-click upgrade path. Belt tests also cover fluid container
conservation and worn-belt/drive/run prerequisites for production.

The supporting checks record **18 Python tests passed**, quest validation
with **13 chapters, 87 native journal entries and 73 generated files**, and
a successful metallurgy resource check. Exact commands and the final client
qualification are retained in [validation.txt](validation.txt).

## Native review method and supplied fixtures

The native client ran in the disposable integrated world `Omni Tool Review`
at 1280 by 800 pixels, GUI scale 3, giving a 427 by 267 logical interface.
The test-only `OmniEquipmentReviewCapture` helper requires the explicit
`copperline.omniReview` property, the exact review world, and its owning
player. It records actual input events, widget bounds, menu slots, and
server state. Screen navigation and crafting used native mouse/keyboard
input; the capture helper did not synthesize those screens or craft results.

`/omni_review portable` explicitly supplied the tool, installed capabilities,
stocked belt, magnet, Project Table, spare equipment, and XP. The supplied
Omni has Survey Cord and Survey Compass attachments, with **no Belt Terminal**.
Automatic maintenance starts Off and has an XP budget of zero. These are QA
fixtures, not evidence of earning resources or paying for workshop fitting
in Survival.

Later, `/omni_review portable_refinery` supplied a refinery, an Industrial
Heavy Water Mill, 1,000 mB of water and 2,000 mB of lava to the same belt.
That fixture directly initializes the workshop for UI review. In particular,
the receipt's nearby table lacking a Toolmaking Module is not evidence of a
player-accessible refinery fitting bypass: the QA command supplies the
capability directly. Equipment payment, progression gates, rejected fittings,
golem interactions, and bucket conservation are exercised by the automated
GameTests identified in the validation record.

## Default selector and belt storage

The [selector receipt](receipts/selector.json) records all nine available
mode buttons, Open Work Belt, Link Equipped Belt, Maintenance Settings, and
the held tool's attachment list. The [belt receipt](receipts/belt.json)
records the resulting native `BeltScreen`/`BeltMenu` and the same tool and
belt UUIDs. This demonstrates belt access without a Belt Terminal attachment.

![Native Omni selector with default belt access](selector.png)

The belt screen uses the shared station frame and capability rail, visible
stored counts, paging, magnet status, and the player's native inventory.
The reviewed image shows two storage pages and a fitted workbench. JEI's
item browser stays clear of the capability rail.

![Belt supplies and workshop navigation](belt.png)

## Actual crafting and return to the same belt

The [workbench receipt](receipts/workbench.json) records the native Project
Table menu opened from the belt, with 64 oak planks in shared supplies.
The [recipe receipt](receipts/recipe.json) then shows the pinned stick recipe:
32 planks in grid slot 1, 16 in grid slot 4, and 16 remaining in shared
supplies. The four sticks in result slot 0 are a preview at this point.

After native result pickup and reopening, the
[post-craft receipt](receipts/workbench-after-craft.json) records 31 and 15
planks in those two grid slots, 16 planks still in shared supplies, and
**four sticks in player inventory slot 43**. Thus 64 original planks became
62 remaining planks and one paid four-stick output. The belt's original
32 stored sticks remain unchanged. Result slot 0 is the next recipe preview;
the hidden pattern slots are remembered samples, not additional owned stock.

The saved grid and pin survive closing and reopening. The
[return receipt](receipts/back-to-belt.json) records `BeltScreen`/`BeltMenu`
again with the same belt UUID, through the Work Belt capability button.

![Reopened workbench after paid native crafting](workbench-after-craft.png)

## Filters and maintenance presentation

The [filter receipt](receipts/filters.json) records the active Filters rail
entry. Sample cells are visually distinct from physical storage and the
screen explains setting and clearing a sample. This capture checks the
filter interface; it does not claim a natural-world magnet collection trial.

![Collection filter samples and controls](filters.png)

The [maintenance receipt](receipts/maintenance.json) records the native
maintenance screen with Off selected, a 100-point XP floor, zero remaining
budget, and zero material reserve. The form separates repair source and
protected limits and explains preservation of an untouched budget. This
capture checks the redesigned layout; it does not establish an XP spend or
an edit-and-resize sequence in this session.

![Maintenance source, reserves, and finite budget settings](maintenance.png)

## Portable refinery controls

The [fixture receipt](receipts/refinery-fixture.json) records the supplied
refinery at zero RPM. The [belt receipt with refinery](receipts/refinery-belt.json)
then shows Start and Fill / drain controls. Native Start followed by Refine
opens the ordinary refinery interface. The
[running receipt](receipts/refinery-running.json) records **256 RPM**, the
same belt UUID, and the fitted reservoirs.

![Running belt refinery using the shared station interface](refinery-running.png)

Returning through Work Belt and selecting Pause produces the
[paused receipt](receipts/refinery-paused.json): the same belt now reports
**zero RPM**, the control reads Start, and processed materials are visible
in its supplies. Fill / drain is appropriately disabled with an empty
cursor. This first native phase establishes navigation and start/pause
behavior; the focused fluid transaction replay follows below. Production
prerequisites are also covered by the automated tests.

![Paused refinery returned to the same belt](refinery-paused.png)

## Final fluid-control replay and retained containers

The first fluid interaction exposed a client-only input bug: the refinery
action correctly returned an empty bucket, but the inherited container
screen subsequently treated mouse release over the external control rail
as an outside-inventory drop. `BeltScreen` now consumes the complete control
gesture, including releases over disabled controls, and recognizes the rail
as part of its UI. No fluid payment logic was changed for this correction.

The client was rebuilt and reopened for a focused native replay, using the
[final class manifest](native-client-final-classes.sha256). Its fixture
reinitialized the supplied loadout, so this replay has a new belt UUID;
that UUID remains unchanged throughout all six receipts below. Both client
and server carried stacks are included in these receipts.

1. [Baseline](receipts/fluid-baseline.json): 1,000 mB water, 2,000 mB lava,
   one water bucket and one lava bucket in inventory, with an empty cursor.
2. [Pick up lava](receipts/fluid-cursor.json): client and server each report
   one lava bucket on the cursor.
3. [Fill](receipts/fluid-filled.json): lava increases to 3,000 mB, water
   stays at 1,000 mB, and client and server each retain **one empty bucket**
   on the cursor.
4. [Disabled controls](receipts/fluid-disabled-controls.json): native clicks
   on disabled Workbench and Start controls keep the same belt screen,
   reservoirs, and empty bucket on both client and server cursors.
5. [Drain](receipts/fluid-drained.json): the empty bucket becomes one water
   bucket on both cursors, water decreases to zero, and lava stays at
   3,000 mB.
6. [Return to inventory](receipts/fluid-returned.json): the drained water
   bucket occupies the former lava-bucket inventory slot 32; the original
   water bucket remains in slot 31. Both cursors are empty.

The XP total stays at the fixture's 500 points throughout this replay.
These observations verify the actual mouse-release path as well as the
server's fluid/container accounting; the earlier server tests alone could
not detect the client-side drop behavior.

![Empty bucket retained after the native fluid action](fluid-filled.png)

## Review boundaries

These are unchanged native framebuffer captures and full receipts. They
cover one window size/GUI scale and the explicitly supplied review world.
They do not establish ordinary Survival progression balance, installation
into the user's running game, or long-duration multiplayer behavior.
Automated gate/payment and persistence results must be read from the final
validation record rather than inferred from the fixture images.

## Release verification

The ordinary release build completed successfully in 17 seconds. The archive
is 2,934,997 bytes, passes ZIP integrity, and excludes GameTest and review
class families. All 805 production classes match the final native client
manifest byte-for-byte; the earlier native manifest differs only in
`BeltScreen.class`. The 29 changed source/resource/test/guide hashes verify
against base `6ad37848c38d747f1e0ce62af87c61dc135e91ff`.

The [release record](release.json) contains the artifact digest and exact
class comparison. The [validation record](validation.txt) records both
clean native shutdowns and the final server, authoring, and release checks.
