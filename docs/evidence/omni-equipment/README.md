# Omni equipment and maintenance review

This record covers ordinary Project Table equipment access, persistent Omni
utility attachments, direct function selection, protected automatic repair,
and the configured playtest equipment allowance. It accompanies the
[toolmaking guide](../../metallurgy-and-tooling.md) and
[playtest allowance guide](../../playtest-equipment.md).

The reviewed implementation keeps the existing Omni item and hammer
presentation. This change does not add mode-specific heads, mode-specific item
art, or a new cogwheel model.

## Automated verification

The [validation record](validation.txt) preserves the authoring results and
the final integrated run:

- **574 required GameTests passed** in the combined Minecraft/NeoForge test
  server, completing in 58.80 seconds. The Gradle run completed successfully
  with exit status 0. This includes the final payer-consent return-transfer
  and very-small-rate copper bench regressions.
- **18 Python tests passed**, using `python3 -m unittest discover -s scripts
  -p '*_test.py'`.
- `python3 scripts/quests.py check` passed with **13 chapters, 87 native journal
  entries, and 73 generated files**.
- `python3 scripts/metallurgy_tooling.py --check` passed with exit status 0 and
  no stale generated resources reported.

The change adds **35 focused GameTests**: 14 maintenance, eight equipment
workbench, seven attachment/interaction, and six playtest allowance tests.
They cover more than the screenshots can establish. The
equipment workbench tests exercise actual payment on output pickup, return of
unspent inputs on close, module removal while a menu is open, preservation of
belt stock and links, and continued gating of advanced work. Attachment and
interaction tests cover donor state serialization, held-tool UUID validation,
offhand fallback, stale terminal access, survey interactions, and prior
permission denials. Maintenance tests cover matching repair materials,
reserves, fractional nugget value, core changes, Mending, spendable XP rather
than historical totals, the savings floor, the remaining allowance, and payer
authorization after a tool changes hands. Playtest allowance tests cover
occupied equipment, full inventories, retries, save/load, clones, and absence
of XP or crafting credit.

## Reviewed source and release artifact

The [source snapshot](source-snapshot.sha256) records 38 changed production,
test, authoring, generated-content, and guide files against base commit
`bbb1303f3a6bab8654442d06b6a479a5b23d1c17`. Unchanged files come from that base.
Evidence files are excluded from this source manifest, so recording the
results does not alter the tested source set. All 38 recorded hashes verify.

The ordinary `-Pdemo -PcopperRelease jar` build completed successfully in
18 seconds with exit status 0. The
[release record](release.json) identifies the artifact and archive checks:

- Artifact: `build/copper-release/libs/mycraft-copperline-0.36.1.jar`.
- Size: **2,639,379 bytes**.
- ZIP integrity check passed. All nine checked new class/resource entries are
  present; no GameTest, PlayReview, or ReviewCapture class families are present.
- The archive contains **686 production classes**. Comparison with the native
  test-profile class hashes found differences only in `OmniMaintenance.class`
  and `ToolmakingMenu.class`, corresponding to the two final server-side edge
  fixes included in the 574-test run.

Artifact SHA-256:

```text
072f5a8b01c4380336150216837b853700bc98ea181058975c16baff3e4c573b
```

This digest identifies the reviewed local artifact. It does not assert
byte-identical Gradle archives on other machines.

## Native review method

The native Minecraft 1.21.1 / NeoForge 21.1.268 client was operated in the
disposable integrated world named exactly `Omni Tool Review`. The review used
Create 6.0.10, JEI 19.76.1.484, and Curios 9.6.1+1.21.1. The initial captures use
a 1280 by 800 window at GUI scale 3, producing a 427 by 267 logical interface.

`OmniEquipmentReviewCapture` is test-source-only and requires the explicit
`copperline.omniReview` system property, the exact integrated world, and its
owning player. It can create/open that bounded review save, request the
guarded equipment fixture, open the actual Project Table menu through the
server, and record live state or framebuffer images. It does not synthesize
the selector or maintenance screen. The selector, settings, inventory, table
navigation, and fitting pickup were exercised with native mouse/keyboard
input. Receipts retain observed input events, widget bounds, client menu
slots, and authoritative server state.

Native observations apply to the test-profile client identified by the
[captured compiled-class hashes](native-client-classes.sha256). The ordinary
release JAR is checked separately by build and archive verification. The
final server suite includes the subsequent return-transfer payer
consent and very-small-rate copper bench repair fixes; those two edge cases
are covered by automated regressions rather than the native session shown
here. The native session finished with a normal game quit, saved all world
dimensions, and exited successfully; its shutdown summary is included in the
validation record.

Two kinds of supplied equipment appear in the evidence. The normal configured
playtest allowance was observed at first login, before the review loadout.
The later `/omni_review equipment` fixture explicitly supplied the Omni tools,
fittings, a stocked belt, Mending, and 500 XP points so their interactions could
be inspected. The fixture is not evidence of gathering or earning those
resources in Survival. Its automatic maintenance starts Off with an XP budget
of zero.

## Initial configured kit delivery

The [bootstrap receipt](receipts/boot1.json) records the four Clockwork armor
pieces already equipped in the inventory's armor slots, an equipped Work Belt
identified by the server, zero belt stock, and zero XP. No equipment fixture
had run at this point. The
[inventory receipt](receipts/kit1.json) records the native E-key press and the
resulting `InventoryScreen`, with the same armor, belt identity, and zero XP.
This demonstrates the configured playtest allowance in a real client session;
the no-repeat and full-inventory cases are established by the GameTests.

![Configured playtest armor visible in the native inventory before the review loadout](initial-kit.png)

## Paid fitting at a plain Project Table

The [fitting preview](receipts/fitting_preview.json) records a real
`ToolmakingMenu` titled Equipment. Its server receipt reports
`tableToolmakingModule: false`. Native button input reached the menu from
`ProjectTableScreen`, and native slot clicks placed the plain copper Omni and
one Maintenance Fitting in the two input slots.

The input and proposed output share tool UUID
`428220d5-a51e-488d-a8b7-86ce37a367b9` and the custom name
`QA - Plain copper Omni`. The output is a preview until taken; the simultaneously
visible input and preview do not represent two granted tools.

The [paid-result receipt](receipts/fitting_paid.json) follows native output
pickup, placement in the hotbar, closing the menu, and selection of that tool.
It records one resulting plain Omni with the same UUID and name, and no
Maintenance Fitting left among the inventory/menu slots. The resulting
maintenance settings are Materials, an XP floor of 100 points, zero remaining
XP allowance, and a material reserve of zero. The server still reports no
Toolmaking Module at the table. The fixture's 500 supplied XP points, 16 belt
copper ingots, and 64 belt cobblestone are unchanged by fitting the capability.

![Real Maintenance Fitting preview at the Equipment bench of a plain Project Table](fitting-preview.png)

## Native controls and repair review

### Direct function selection and readable settings

The [selector receipt](receipts/selector2.json) records the native Shift-key and
middle-button press in the world, followed by `OmniFunctionScreen`. The visible
mode labels fit their buttons, and the frame, title, explanatory text, and
controls remain crisp. The world backdrop alone is blurred. The selected
Wrench mode and the equipped tool's wear, XP, and belt stock are unchanged by
opening the selector.

The earlier input pass also recorded an actual
[Wrench choice](receipts/mode1.json), followed by an
[ordinary middle-click](receipts/plainmid1.json) with no modifiers. The latter
left the screen in the world and retained Wrench mode; it did not open the
Omni selector. Those input observations preceded the presentation fix and
shorter labels; the selector input handling was unchanged by that correction.

![Omni function selector with readable direct choices and belt/settings actions](functions.png)

The [maintenance receipt](receipts/maintenance2.json) follows a native click on
Maintenance Settings. It exposes Off, Materials, XP, and Materials then XP,
along with the XP floor, remaining one-time allowance, and material reserve.
At this point the server still reports Off, 120 damage, 500 supplied XP points,
and 16 copper ingots in the linked belt. Opening the settings screen did not
spend either source.

![Maintenance settings with explicit source, XP allowance and reserve controls](maintenance.png)

### Explicit XP budget spent once

Native field editing selected XP repair, entered an XP savings floor of 495,
and explicitly assigned a budget of 3 points before saving. The
[paid XP receipt](receipts/xp_paid.json) records the resulting server state:

- Tool wear fell from **120 to 114**, restoring six durability.
- The player's supplied XP fell from **500 to 497 points**.
- The remaining allowance reached **zero**. Repair stopped while wear still
  remained and the player was still above the saved 495-point floor.
- The belt retained **16 copper ingots** and 64 cobblestone.
- The held tool UUID and its linked belt UUID match the pre-save receipts.

This native observation demonstrates spending exactly the explicitly assigned
allowance. Automated tests separately establish refusal below the savings
floor, missing Mending, unlinked belts, and missing payer authorization.

### Protected material reserve

Native settings input next selected Materials and protected 15 full material
units. The [material-payment receipt](receipts/materials_paid.json) shows one
copper ingot consumed from the belt, reducing its stock from **16 to 15** and
wear from **114 to 69**. XP remained **497**, with no remaining XP allowance.
The original tool and linked belt UUIDs were retained.

The [later settings receipt](receipts/maintenance_configured.json), 377 client
ticks afterward, still reports 69 wear, 15 copper ingots, and 497 XP. The saved
reserve is 15. This shows the running repair loop stopped at the protected
material stock while the tool still needed repair.

### Original belt access and plain-table navigation

The [belt receipt](receipts/belt2.json) records the native selector action
opening `BeltScreen` and the server's `BeltMenu`. It reports the same equipped
belt UUID and tool link as the repair receipts, with 15 ingots and 64
cobblestone. The tool remains in Wrench mode: opening belt storage is an
immediate utility action and does not replace the selected work function.

![Installed terminal opens the original equipped Work Belt](linked-belt.png)

Finally, the guarded helper opened the actual Project Table menu again and a
native click selected Equipment. The
[equipment receipt](receipts/equipment2.json) records that screen transition,
the real `ToolmakingMenu`, and `tableToolmakingModule: false`. Gear and Material
labels and the empty-input status are readable without overlap. Tool identity,
Wrench mode, repaired wear, XP, and protected belt stock remained unchanged.

![Equipment access from a plain Project Table with clear slot labels](plain-table-equipment.png)

## Reproduction

With the repository's Java 21/Gradle environment, run:

```bash
python3 -m unittest discover -s scripts -p '*_test.py'
python3 scripts/quests.py check
python3 scripts/metallurgy_tooling.py --check
sha256sum -c docs/evidence/omni-equipment/source-snapshot.sha256
./gradlew -Pdemo -PcopperTests runGameTestServer --console=plain
./gradlew -Pdemo -PcopperRelease jar --console=plain
```

For the native review, launch the test client with
`-Dcopperline.omniReview=true`. In its game directory, write a request such as
`boot1 bootstrap` to `omni-equipment-review.request`. The first word is a unique
request nonce; use a different one for each request. Actions are `bootstrap`,
`equipment`, `table`, `state`, and `capture`. The helper only bootstraps the
exact review save and verifies an existing save's level name before opening it.

Observe the initial inventory before requesting `equipment`. Then use native
Shift + middle mouse while holding the Omni, select its controls normally, and
request `capture` or `state` after the action settles. `table` opens the actual
Project Table menu; click Equipment and perform the fitting transaction through
its ordinary slots. Each receipt is written as
`omni-equipment-review.<nonce>.json`; a capture also writes
`screenshots/omni-equipment-<nonce>.png`.

The review does not establish a full natural Survival progression playthrough,
long-duration economy balance, or compatibility with every external mod. The
tested behavior and observed transactions are identified above so those limits
do not obscure what was actually exercised.
