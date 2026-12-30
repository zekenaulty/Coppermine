# Workshop and Blueprints · #504

The original navy boards came from client code. The new screens reuse the approved watermill, funnel and table paintings with live parchment, station buttons, item stacks and text. The user can still act only on the server's offer.

## Start here

These are in-game comparisons at 64×, GUI 5. In each pair the left side shows #836 and the right shows the interface trial. The workshop rows show the same north-facing lot and its instructions. The water bill stayed at a gearbox, shaft, water wheel, six solid blocks and one water bucket.

![Workshop before and after](workshop.jpg)

The library rows show the learned design, its last material and the same private save confirmation. In the middle row the earlier table was unlinked, hence the disabled Save survey. The arrows navigate **designs**. More cycles through **materials** for one design.

![Library before and after](blueprints.jpg)

| Further evidence | What to compare, left to right |
| --- | --- |
| [Eligibility](registration.jpg) | Accept the commission and inspect at 72/72. |
| [Water drive](production.jpg) | One layer, started guide, structurally complete, then production proven. The stone floor already met the trough floor requirement. |
| [Automatic line](automatic.jpg) | Initial bill and Test available, verified batch and next preview, offer and No. |
| [Tier IV previews](variants.jpg) | Ore mill and Crushing plant, Island page two and Style page one, fitting and return. |
| [Entry and Back](entry.jpg) | Original unlinked form and returned linked form, the marker and a compact table. |
| [Library operations](library.jpg) | Linked and unlinked views, rejected print and private selection, refreshed designs and paid receipt. |
| [Outstanding copies](capacity.jpg) | Full at 16 and the warning with Save disabled. The bottom row compares the same full shelf after a restart with a fresh player’s empty shelf. |
| [Adjacent scales](adjacent.jpg) | Same 64× pack at GUI 4 on the left and GUI 6 on the right. Ore mill, full shelf and the private save confirmation. |
| [Other editions](scales.jpg) | 32× GUI 4 and inherited 16× GUI 6. Compare the book, learned design and save prompt. |
| [Instructions and costs](details.jpg) | How to, the fitting dialog and the full name behind an abbreviated bill row. |
| [Related stations](neighbors.jpg) | Project Table and Coordinator, 64× GUI 5 above and 16× GUI 6 below. |

[Frame index](frames.tsv) · [Selected inputs and game messages](sequence.tsv) · [Inventory samples](inventory.tsv) · [Editable art workflow](../../../art-and-assets/copper-canvas/notes/station-books.md)

## Capture revisions

Captured in a disposable McBotty client at 2560 × 1440, English, Minecraft 1.21.1, NeoForge 21.1.268, Create 6.0.10. The contact sheets use a centred 320 × 240 logical crop reduced to 736 × 552 per frame, except full-window registration, adjacent scales and neighbours. Frame index hashes refer to the original PNGs before display resizing and JPEG encoding. The index records the bridge action and game tick. All paintings and pack ZIPs remained byte-for-byte outside this change.

| Build | Source | Local 0.41.0 JAR SHA-256 |
| --- | --- | --- |
| Before | #836 head `28bcd6621800dd58584cc457b1020a5779f001ce`, identical tree to main `196745556e1b8bc4983dbc78ac030bf7dcb91bbf` | `e90810305690b9de324b7ed2ed1346323e0a5412f56e15a1d2675e12e1df5c95` |
| Pilot | `9cb78d522cdd98915dafb5c62c0dd849537de008` | `444f6565993ab37a2f0282956d2a91f329f13ae087aa5a144ea0c18eb76454a0` |
| Transactions | `4aeb452fef1c120d774999cf83c1ea2f9774fe0d` | `b082207a7b4c5bdf8222e5113bcaeffe7db81d4653f2a015f047971c7b0f92b8` |
| Final spacing | `b833c9b23a06eef037b4e8a173588aeb1f227629` | `562db01bbd7846a42bbd99e21fd140ad63c08e353ee2f2f5b8a3816e46f2eb63` |

The published [#836 build](https://github.com/zekenaulty/Coppermine/tree/158ce83e687fc1a853b3365c2154cbaa49ccedae/versions/0.41.0/196745556e1b) and the local baseline matched byte for byte. Only seven decompressed class entries differ in the final build, all inside MillUpgradeScreen, SchematicScreen or SurveyClient. The pilot informed the design. The frames used here come from the other three revisions. The final adjustment moved the orientation label up and the row of variant and page buttons down one GUI unit each, and reduced the diagram backing by one unit. It was checked by reopening the same completed site. Earlier progression and payments were not repeated after that spacing change.

## Reproduce in a disposable fixture

1. Start a new flat Overworld (seed 50435 here). Stage level stone bricks at Y 99, an adult villager near a bell at (34,100,39), a village noticeboard at (36,100,40) and a Schematic Table at (36,100,38). Switch to Survival. Select Milling house on the noticeboard and accept. Use the issued sheet facing north on (40,99,40) while the lot still needs work.
2. Stage the four corner posts, plank roof, Millstone at (41,100,38), vertical-axis cog behind at Z 37 and upward crank above it. Return to the same board near the villager and Inspect at 72/72. This earns the design and registers the lot. Crouch-use a plain book on that original Millstone. Compare the water bill, layer arrows, layer scope, How to, Next and Prev, Supplies and Back. The first preview was 78 keep, 10 add, one swap, zero blocked.
3. Link markers at (36,100,35), (34,100,35), (36,100,33) using Link in line. Put a copper block in the middle. Use Link markers at the table. Save the frame name `copper_sample`. Enter Blueprints and inspect both pages. Back returns to the table. The cleanly closed fixture here was copied before the two candidate runs. Each used the same registered lot `0c3f271b` and learned plan, with no ledger edits or screen injection.
4. Try Print copy without supplies. The game requests paper and ink. Save survey, confirm Save / replace?, move to the survey and back. Reopen with supplies in inventory. Print the second design. In both runs paper and ink went 18 → 17 each, one personal blueprint appeared, and the refreshed selection remained on design 2 of 2. An unlinked second table retained the private library and disabled Save survey.
5. Start Guide all. Stage the [floor mill water layout](../mill-access-784/README.md) on the original machine. At +8 RPM the complete 89-cell structure alone kept Finish disabled. The first three drops missed and returned. One fresh drop from the rim looking into the opening registered one wheat, then flour. Reopen the book and choose Finish. The subsequent preview showed the same site at Tier III.
6. Start the next guide. Stage the permitted gable substitutions and a barrel and inward feed at X 39 and 40, outward exit and barrel at X 42 and 43, all at Y 100, Z 38. Both Precision Funnels point east. Select the collected flour in the outlet filter. The sample stayed in inventory. Choose Test and move one wheat from the hotbar into the supply barrel. The server reported a clean supply barrel, one wheat in the running mill and then one flour in the goods barrel. All 142 cells matched. Finish registered Tier III.
7. From the Tier IV preview open How to → Fit 2 funnels. The offer uses the server bill. No returned to the same instructions and left inventory unchanged. Escape also returned to the book. Reopen and choose Yes. The bag exchanged two Brass Funnels, two Brass Sheets and two Comparators for two Precision Funnels. Both installed block entities were still present. The [inventory samples](inventory.tsv) show player inventory only. The filter ghost and equipped belt contents are excluded.
8. The automatic sheet pairs the initial Tier III bill with the ready-to-test condition, a verified batch with the next preview, and the paid offer with its return screen. Both Island and Style bills were opened. Use a Project Table and a module-equipped Advanced Refinery, then choose Production (P at GUI 6) on the latter. The two modules were staged in the disposable refinery. Those are visual checks on the unchanged screens, with no real orders submitted.
9. Use resource packs and video settings to reload with 32× at GUI 4 and 16× at GUI 6. Recheck preview, instructions, fitting, linked library, save prompt and Back. At 16× hover over the long water mill name. Print the learned plan 15 times. The inventory held 16 personal sheets with 16 distinct Copy IDs. Paper and ink each fell from 17 to 2. Print became Void lost. Open the warning once and choose Back. No sheet was invalidated.
10. Save and quit. Open the same world on the final spacing build. Switch from Ore mill to Crushing plant and back. The bills had two and three pages respectively, for the same lot. Try Next, Prev and the fitting return. Open the Survey Marker and close it. The table still listed two designs with 16 sheets outstanding. Back returned to the linked frame. Recheck the 64× views at GUI 4, 5 and 6. The inventory payload after navigating the full shelf (20:06:16) matched the one before restart (19:55:51) byte for byte, including all 16 Copy IDs. The SHA-256 of the logged inventory text after the entity data prefix was `1201d2eee13c8832a1f77543ca76eb83bfc88789e331ceead1e2950fbe1473a4` both times.

11. In a second fresh flat world, stage the table alone, switch to Survival and enter Blueprints. With no designs and no linked markers, both arrows, Save survey and Print copy were disabled. Back reopened the same unlinked table.

The sequence file lists selected game messages and input locations in GUI coordinates. On the 512 × 288 canvas, the fitting dialog's No is at (325,177), Yes at (187,177). On the 427 × 240 canvas the same library control at (228.5,218) first prints and later opens the warning. Timestamps use local Central time on December 29. World staging used commands for blocks, supplies, positioning and fixture setup. Eligibility, designs, offers, payments and tier changes used the actual game controls.

## Build and interpretation

The local Java 21 builds used the existing offline caches. `-Pcoppermine -PcopperTests compileJava`, `-Pcoppermine -PcopperRelease jar` and `scripts/publish_builds.py check` passed. All 83 mod station illustration, sprite, metadata and theme files in the candidate JAR matched the source files. The separate English label audit still reports its two known sample widths, 46/44 for “1000 hits” and 55/52 for “✔ Machines”. Neither is on these screens.

All five focused tests and a dry run over the three actual ZIPs passed locally. This exercised the private request preview and real pack inheritance before proposing a release. The [brief](../../../art-and-assets/copper-canvas/notes/station-books.json) records the plate hashes. These comparisons use stock Test 0033 materials. No new painting, API submission, raw response, pack override or publication is part of this work.

| Edition | Test 0033 ZIP SHA-256 | Effective kit digest from the dry run |
| --- | --- | --- |
| 16× | `d02cdcb3e46f9de65334842d899470e1776acd7e9fbf7f557406ffd0be41a4b1` | `9359e36605536f24364dc305e1b21062a38b4368bb96872197273cbd3da7d63b` |
| 32× | `704883e9ac163e6186f577f4284cf53c57202ee90041bedd017e35084f88b5fc` | `8037e4c3d684a5b0b64d318e9634e5ce0a51edc07e452756693ccdabe8cfe65e` |
| 64× | `ca6720940617faaec1993cfadd0898c477e2a2b04bbf051a3c237275ac5fcba4` | `12702dc0bf190f85b9837bb046e9b8179d89602ba87ea0162fcdd80a49af5fe7` |

## Scope and limits

- The test used English at 2560 × 1440 with GUI sizes 640 × 360, 512 × 288 and 427 × 240. The 64× comparison covered all three sizes. The separate 32× and 16× checks used GUI 4 and 6 respectively. The action and inventory tables are selected observations from local integrated servers. The registered site came from a Survival inspection. Commands supplied the fixture, including building blocks and processing inputs.
- This covers two successful upgrade tiers, the next variant choices, a private save and print, and the void warning. It does not certify Tier IV completion, final upkeep, the Clockmaker branch, belt-only payment, every locale, narration or multiplayer permission races. The tests stopped before invalidating copies. No export, live publication or rebuild was tried.
- The pack matrix is Test 0033. The release owner still needs a smoke check with the unified packs and the eventual mod build, especially the native 16× controls, 64× GUI 6 and the overflow tooltip. The server, progression, art, theme and pack outputs are unchanged here.
