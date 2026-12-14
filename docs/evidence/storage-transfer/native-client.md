# Native storage-transfer review

The transfer dock passed the bounded native client review: six host layouts, a real table import/export round trip, cursor safety on the table and belt, and three minimum-size layouts. Both client runs saved the review world and exited successfully.

**Reviewed base:** `1c4f647eafbd80706c8b11945a36d26c8465b0b5`, with the transfer feature present in the working tree. The 48 production classes used by the native client are pinned in [native-client-classes.sha256](native-client-classes.sha256). The later PR46 base, `66af6138605fb4688e9432d8e039ce47c679ef17`, and its runtime additions were **not** exercised by these native runs. Subsequent integration, server tests, and release qualification have separate evidence.

## Fixtures and method

The test-only `TransferDockPlayReview` and `TransferDockReviewCapture` helpers require the exact, locally owned integrated world **Omni Tool Review**, the `copperTests` profile, and `-Dcopperline.omniReview=true`. They supply review stores and open the actual production menus. They do not insert dock items or invoke the transfer action.

`/transfer_review setup` supplies a Project Table, Advanced Refinery, Quarry Refinery, Artisan Golem, Companion Golem, and a one-page Work Belt. It supplies the player's inventory with a named packed Project Table containing 256 cobblestone and 17 copper ingots, two empty carrier items, and seven sticks. Host stock includes 16 iron ingots in the table. This is a supplied QA fixture, not Survival acquisition. The donor is filled through four legal stacks of 64 cobblestone and packed with the normal `saveToItem` path. The successful setup receipt contains `fixtureReady: true` and the serialized counted stock.

The review ran on Minecraft 1.21.1 / NeoForge 21.1.268 in the demo modpack, using an isolated Xorg display and native XTest input. A local init script enabled the review property and window dimensions for the client run:

```text
python3 /workspace/scratch/75a1f54ef5f0/build-tools/gradle-run.py \
  -Pdemo -PcopperTests \
  -I /workspace/scratch/75a1f54ef5f0/build-tools/omni-client.gradle \
  runClient --no-daemon --console=plain
```

The first run used a 1280×800 window at GUI scale 3, producing a 427×267 logical viewport. The second used 960×720 at the same scale, producing 320×240. The original launch dimensions were restored after review. The local runner is `build-tools/run-native.py` outside the repository; the in-repository review helpers are confined to `demo/src/testmod`.

Requests of the form `nonce table|advanced|quarry|artisan|companion|belt|state` in `runs/demo-client/transfer-dock-review.request` select a fixture menu or collect its state. The existing Omni capture helper records the live screen. Physical slot clicks and Import/Export/Transfer actions came from native mouse events. Raw input acknowledgements preserve the event coordinates and success status.

## Verified behavior

- Every newly opened eligible host showed **Import** by default. The six layouts include both refinery types and both golem types. Empty docks left Transfer disabled.
- Native clicks picked up the donor from the player inventory and inserted it into the table's real dock slot. Insertion alone did not move supplies.
- Clicking Transfer imported **273 items**: 256 cobblestone and 17 copper. The table retained its existing 16 iron, and the packed carrier remained a single named item with empty counted stock.
- Clicking the direction control and Transfer exported **289 items**, including those 16 iron. The table became empty, the same carrier contained all 289 items, and native clicks returned it intact to the original inventory slot.
- With **seven sticks on the cursor**, left and right clicks on the blank card, then clicks on disabled direction and Transfer controls, preserved all seven sticks on both the table and belt. Direction, stored supplies, carrier contents, and nearby item drops remained unchanged. The sticks were then returned to inventory normally.
- At **320×240**, the table, Advanced Refinery, and Quarry Refinery retained their transfer slot and both controls within the viewport. The Advanced card title elides at this narrow width; both button labels remain readable. JEI's ingredient area respects the dock. The existing FTB sidebar overlaps parts of the left station rail at this extreme size; this review does not claim to resolve that separate overlay.

The `dock-table-import`, `dock-table-export`, `dock-table-returned`, `dock-table-boundary`, and `dock-belt-boundary` server receipts establish the quantities and cursor checks. Use the `*-server.json` transfer receipts for fixture stock; the generic `*-client.json` capture also contains older Omni fixture fields that were not used for these assertions.

## Retained screenshots

- [Project Table after native import](screens/dock-table-import.png) and [after native export](screens/dock-table-export.png).
- [Advanced Refinery](screens/dock-advanced-clear.png).
- [Quarry Refinery](screens/dock-quarry-default.png).
- [Artisan Golem](screens/dock-artisan-default.png).
- [Companion Golem](screens/dock-companion-default.png).
- [Work Belt](screens/dock-belt-returned.png).
- Minimum-size [Project Table](screens/dock-table-320-clear.png), [Advanced Refinery](screens/dock-advanced-320-clear.png), and [Quarry Refinery](screens/dock-quarry-320-clear.png).

Only these ten focused PNGs are retained. Raw receipts preserve the wider sequence, including intermediate cursor states. Some raw capture receipts therefore refer to intentionally omitted intermediate PNGs.

## Runtime and input evidence

[native-run-receipt.json](native-run-receipt.json) records the base, launch sizes, verified control rectangles, full local log paths and hashes, and successful shutdowns. Both runs reached Save and Quit to Title, then Quit Game, and returned process exit code 0. Title-screen capture receipts intentionally report that the integrated review-world guard no longer applies.

[button-packet-codec.txt](button-packet-codec.txt) contains the pinned runtime JAR path, SHA-256, and `javap` evidence that `ServerboundContainerButtonClickPacket` encodes both fields as `VAR_INT`. Button IDs 1000 and 1001 are representable in this pinned runtime; the successful native toggle and transfer also demonstrate the production packet route.

This native review covers the shared interaction path, representative layouts, and the two custom mouse-boundary implementations. It does not claim a manual transfer matrix across every carrier/host pair, physical world-interaction acquisition, or runtime coverage after PR46. Those broader storage combinations are addressed by the server test suite. No production source changes were needed as a result of the final native pass.
