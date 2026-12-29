# First workshops and village noticeboards

McBotty drove an isolated client at 1280 × 720 with Coppermine's mod set. The development JAR had SHA-256 `7ea70a1a6737ccfe90688acea7431cb338522746e3168ab96336326d9021b154`. This pilot predates the new quest cards and the centered expansion lots described below. The screenshots show the board, placement and operating paths. They do not attest to quest text or every seed.

## Four starts

The client created fresh worlds through the normal world creation screen using seed `780028`. The board, villagers and bell were generated. No commands supplied any of them. Board interaction was in Survival. Commands enabled travel, lighting, inventory setup, staging the block changes and inspecting machine output.

| Start | Where the board appeared | Interaction |
| --- | --- | --- |
| Ocean | [Landing](oceanhome.png) at 1, 64, −2 | [Open notices](initialocean.png), [lock reason](ocean-locked.png) and [filters](ocean-filter.png) |
| Sky | [Landing](skyhome.png) at 1, 64, −2 | [Open notices](skynotice.png), [anchor a job](sky-plan.png), [confirm cancellation](sky-confirm.png), [reopen](sky-cancel.png) |
| Stone | [Village square](stone-board.png) at 156, 64, 0, near the bell at 158, 65, 0 | [Read the board](stone-open.png) in the village found 160 blocks away |
| Wilds | [Plains village](wilds-board.png) at −350, 88, 724, by the bell at −348, 88, 722 | [Read a local resident's notices](wilds-open.png) |

## Three hand-cranked workshops

Accepted each job on Ocean's board. Used its blueprint on the ground, staged the 4×4 construction with ordinary blocks and connected Create machines, and used the in-game crank with an empty hand. The resident inspection is the existing structure check. A running demonstration is useful for teaching and testing, and is optional for these three jobs.

| House | Position and test |
| --- | --- |
| [Milling guide](mill-guidance.png) · [built](mill-built.png) | Ground 5, 63, 11. One wheat produced two flour and seeds in the Millstone. |
| [Pressing guide](pressguide.png) · [built](press-built.png) | The board [refused an overlap](lot-blocked.png) at 0, 63, 11 after the mill was inspected. The same sheet anchored at −7, 63, −13. The Depot held one copper sheet after pressing a copper ingot. |
| [Mixing guide](mix-guide.png) · [built](mix-built.png) | Ground 33, 63, 26 on a founding terrace. Crank from **inside** the shelter. The first approach hit the terrace fence. After inspection, turning from the doorway mixed sand, gravel and one clay ball into two dirt. |

[All three notices](three-paid.png) changed to Done with 225 total village reputation. The inspection taught each design and reserved the corresponding expansion lot. This pilot used a corner-aligned outline and 12 layers for the mill.

## Independent workshops

Following [#784](https://github.com/zekenaulty/Coppermine/issues/784), the [final lots](../../village-works.md#the-first-three-workshops) center the entrance and allow 16 layers for the mill. The starter structures and drives are unchanged. The `starter_workshops` GameTests cover all four orientations, paid inspection, two personal copies nine blocks apart, recovery, a save round trip and the fit of each authored mill and crusher layout. The branch independence check changes a detached record only. There is no playable upgrade action yet.

In a second test on `617d69d9` (JAR SHA-256 `52b468a29105c59d8e03b081e361cf57e2958f3fd76547665a0be66dc03433a0`), the Stone [Milling house notice](mill-stone.png) supplied the [first plan](mill-anchored.png). Commands staged a test floor, materials and construction above the village. A visit to the requester paid 448 XP, 320 Mining marks, 75 reputation and 30 trust. The [Schematic Table](mill-printed.png) printed a personal copy. With eight blocks between anchors, the game [rejected the overlapping lot](mill-overlap.png). One step farther, [the same sheet anchored](both-preview.png) with its own violet 9×9×16 outline beside the first mill.

After saving and reopening, [both mills](pair-reloaded.png) remained and the [board](pair-board.png) showed a single completed commission. The saved village had 75 XP and one paid plot, with two distinct manual stage 1 records in the dimension ledger. Both faced south, spanned Y 86–101 and Z 13–21, and belonged to the same village.

| Copy | ID prefix | Ground | Reserved X | Entrance | Hand drive |
| --- | --- | --- | --- | --- | --- |
| Commission | `a756e3f3` | 151, 86, 13 | 145–153 | 149, 86, 13 | 150, 87, 15 |
| Reprint | `0027a989` | 160, 86, 13 | 154–162 | 158, 86, 13 | 159, 87, 15 |

This trial covers mills. The subsequent change from six to nine layers for press and mixer lots follows the declared dimensions of the two crew sheds. GameTests check all six target envelopes and street alignment in each direction.

## An existing specialist design

In Stone, the Line Fitter's [Cobble feed ore mill](ore-full.png) used the same physical projection at 157, 63, 4. Crouch-use with an empty hand [returned the sheet](ore-recovered.png). [The board still showed the accepted contract](ore-status.png). Set aside canceled it. This trial did not attempt industrial payout.

## Three functioning mills and a low ceiling

On `b8afc76b` (JAR SHA-256 `1fe3fd2bcd7b054b377d8d29273fff5be63e1c14b6d84bec551e2c515e51d0c8`), the same disposable Stone world reopened with the first pair in place. McBotty ran in Survival. Commands staged the floor and ceiling, materials, block changes, travel and output queries. The noticeboard, table, sheet and cranks used game inputs.

- The [press](press-placed.png) and [mixer](mix-placed.png) each displayed a nine-layer reservation. After hand cranking, the Depot at 150,87,24 held one copper sheet and the Basin at 159,87,24 held two dirt.
- After both inspections the table offered [all three designs](three-designs.png). With another mill print, [eight across](mill-side-8-north.png) overlapped and [nine across](mill-side-9-north.png) anchored on all four headings. I recovered the sheet between placements. A floor at Y 98 (+12) and one at [Y 101 (+15)](mill-high-101-3.png) both conflicted with a finished mill. All four facings failed at +15. [Y 102 (+16)](mill-high-102-0.png) worked and the sheet could be recovered.
- I finished [the third mill](mill-third.png) under an existing stone ceiling twelve blocks above its floor. The test still found stone at 142,98,14. It would need an obstruction check before a taller conversion.
- [All five workshops](five-works.png) kept distinct stage 1 records in one settlement. The western mill added ID `1418298a` at 142,86,13. Its lot spans X 136–144 and abuts the paid mill. One wheat in each mill produced 2, 1 and 2 flour at X 141, 150 and 159 respectively. After reopening the world, the same output inventories remained and the [board](three-jobs.png) still showed three paid jobs and 225 village reputation.

This exercise used one live player. The competing completion check uses two server test players. Water power, automated conversion, branch choices and claim retirement are tracked in [#784](https://github.com/zekenaulty/Coppermine/issues/784).
