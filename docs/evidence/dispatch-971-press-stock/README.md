# Press orders and rear crew · #971

**Astra — Dispatch | Host: Codex desktop, cloud | Harness: Codex | Model: OpenAI GPT-6 (variant and effort not exposed)**

Directed engineering evidence only. Keep out of first encounters. The evidence branch is separate from the change. No world or runtime is included.

## Which builds

- Base #978 `9de1deb2f1680203313c28bf8a14a414d8503fa6`.
- **c** at 854 × 480, GUI scale 2. First compact candidate with the original line wrapping. Apply the patches in [compact-overlay.json](c/compact-overlay.json) to the five named production sources of `8f6e95274c6b58bc6c2fb7c78353ce42525c4d0a` to reproduce the earlier wording. The JSON includes the resulting SHA-256 for each file.
- **w** at 1280 × 720, scale 2, `8f6e95274c6b58bc6c2fb7c78353ce42525c4d0a`. Pairs of ingredients share a line. Read the active profile from each server sample after Save and Quit and rejoin.
- **f** at 854 × 480, scale 2, `3491c793a426107fce834f42d3c417f57c77e1a7`. This version names the item in the barrel, distinguishes setup and states the purpose of the Assembly order. The count labels handle individual items.

- **g** at 854 × 480, scale 2, final candidate `5200f5a21f861da91873c356cdf90d87340bc2ee`. Presentation-only follow-up for the refusal and coordinate wrap, plus regression coverage.

## Setup and limits

For each original pin use the repo's locked runtime. To stage only in a new disposable singleplayer instance, set H to an empty temporary directory, put [DispatchShop971.java](DispatchShop971.java) under its stock-qa directory, and pass `-I /path/to/stock-qa.gradle` to the offline `-Pcoppermine -PcopperRelease jar` build. This adds the fixture to the QA JAR only. The per-run digests refer to those instrumented builds. The production check omits the script. Use the isolated McBotty client, new world seed 971805, cheats for setup, Survival for the checks. Input logs retain requested actions and frame names, including intermediate captures omitted for space. Server logs are filtered to the fixture lines. Read the samples chronologically. Multiple observations in a tick do not represent additional inventory.

The fixture installs the authored tier on an empty lot and registers it for the builder. It sets the rear compact drives to 64 RPM. Wait for water to settle and workstations to link. The first sample is taken at placement and may still report water or drive setup. No claim about building costs, earning a tier, timing, or player discovery. Ground, camera, job site, restarts, stock, rear targets, changed channel and invalid request are directed. The fixture can supply one Alloy or complete the non-sheet parts of one bill directly in the drawer. It never supplies Copper Sheets or conduits. The front ingots come from item commands. All seven connections, normal job choices, confirmations, refreshes and repairs use the game UI. The invalid index is a separate server probe. Hardware, crafting, consumption and collection use the installed game.

## III · South · Normal

[Server](c/server.txt) · [inputs](c/input.jsonl) · [setup](c/iiiLocked.png) · [busy refusal](c/returnedReview0.png) · [both shortages](c/switchReviewDone.png)

Four ingots really became [four sheets](c/fourStore.png) under Copper Sheets. An early switch had to wait for the press. After confirmation all four were still in the barrel. The front drawer, Depot and high barrel were empty. An out-of-list choice left the selected job intact.

The player moved those four sheets to [Supplies](c/manualSupplies.png) with inventory clicks. The screen requested [drawer parts only](c/drawerOnly0.png). Staging one Andesite Alloy [reduced the shortage by one](c/drawerPartial0.png). Completing the bill consumed the four sheets, two Alloy and one each of Redstone Dust, Shaft and Fluid Pipe. Eight conduits arrived.

Restocking only those other parts gave [ingots only](c/ingotsOnly0.png). Four new ingots paid the second batch with no sheet handling. [Three sheets and one item on the Depot](c/during3.png) still covered the batch. [Observed delivery](c/during4.png) and empty inputs then coexisted. The [16 conduits](c/freshDelivery.png) stayed in the receiver through a staged channel change and [one face repair](c/restoreDone.png).

## IV · East · Normal, Easy, Expert, Extreme

[Server](w/server.txt) · [inputs](w/input.jsonl) · [IV installed](w/fourManage.png) · [V preview](w/previewV.png)

After settlement the powered 64 RPM rear Press Golem was linked with no V bonus. With its target and a Gold Ingot staged it made a Golden Sheet. The player set the seven connections and saved and rejoined the same disposable instance between profile changes. The coordinates changed with the lot. The front barrel was at 20, 80, 6, the table at 18, 80, 5 and the output at 18, 82, 6.

| Profile | Front copper per eight | Other Supplies besides 2 Andesite Alloy, 1 Redstone Dust, 1 Shaft and 1 Fluid Pipe |
|---|---:|---|
| [Normal](w/eastLocked.png) | 4 | None |
| [Easy](w/easyPreview0.png) | 2 | [None](w/easyPreview1.png) |
| [Expert](w/expertPreview0.png) | 2 | [Pressure Frame, Ceramic Seal](w/expertPreview1.png) |
| [Extreme](w/extremePreview0.png) | 2 | [Reinforced Frame Bank, Thermal Regulator](w/extremePreview1.png) |

Easy and Expert were preview checks. On Extreme, confirm the conduit job, check an invalid index, [inspect changed settings](w/eastBreak0.png), repair one face and restock the displayed bill. The actual table and feed emptied. The high barrel held eight conduits, the separate rear drawer still one Golden Sheet. This run used the same line over restarts and a fresh order on Extreme. No claim about changing profile mid-craft.

## V · North · Normal

[Server](f/server.txt) · [inputs](f/input.jsonl) · [V overview](f/fiveManage.png) · [V preview](f/finishedV.png)

The rear Press Golem and Mechanical Assembly Golem were both at 64 RPM on the same rear table with the V bonus active. The fixture selected Golden Sheet and provided one Gold Ingot. It then selected Precision Mechanism and provided five each of Cogwheels, Large Cogwheels and Iron Nuggets. The rear drawer went from one sheet and five large wheels to zero of each and one Precision Mechanism. This was a single successful attempt. Salvage is possible. The readback tracks the gold, sheet, large cogs and mechanism at the rear, not every intermediate part or a speed comparison.

The separate front order pressed four Copper Ingots into sheets. Trying to switch while the head returned gave [a correct refusal followed by a misleading refill cue](f/northReview0.png). After waiting, the same job could be selected. [Service](f/northActive0.png) and the server agreed on four retained sheets. We checked a bad index, then a changed face and its repair. With the other parts staged in front and four fresh ingots in the second barrel slot, eight conduits went to the high barrel while all four earlier sheets stayed in the first slot. [Stocking for another eight](f/northPaid0.png) does not undo that payment.

Run `python3 -B verify.py` here to reconcile the saved counts. Run the repository GameTests with `-PgameTests=pintheprofilesownconduitrecipe,switchinstalledjob,directbuilderplansurvivesinterruption,pressingordercraftstwo,presssharesitsgoldsheets,originalpressshiftsstay,sharedmilldrivesboth` for the focused server coverage. The active upgrade still needs Finish. The separate new personal print case in directBuilderPlanSurvivesInterruption checks automatic completion.

## Final compact refusal and retry

[Inputs](g/input.jsonl) · [readback](g/server.txt) · [setup](g/finalLocked.png) · [bill](g/retryChoice1.png) · [refusal](g/retryWait.png) · [retry](g/retryAfreshReviewDone.png)

While the press was working, a real switch attempt left Copper Sheets selected. The first two samples around the refusal show the same four units as 1 sheet + 3 ingots, then 2 sheets + 2 ingots. The screen now explains to retry before restocking the old job. When the head returned, choosing and confirming conduits succeeded. Four sheets remained in the barrel with the front table empty. The header, explanation and coordinates fit the compact display. This pass only rechecks the changed presentation. The payment cases are in c, w and f.
