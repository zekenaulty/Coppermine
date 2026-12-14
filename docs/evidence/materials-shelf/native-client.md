# Native materials-shelf review

**Passed:** both shop frontends completed a real native purchase; the exact Bronze Ingot gate survived returning its first ingot to the chest, while Bronze Sheet remained locked. The final client saved the review world, reached the title screen, and exited with code 0. No production change was needed during this review.

The reviewed base is `dcc9f606873950eaba82e8751f712a712a7f6859` with the materials feature in the working tree. [native-review-receipt.json](native-review-receipt.json) pins the seven relevant production classes, both final test helpers, and the generated quest-book files. Production class hashes were unchanged after the client run. The client used Minecraft 1.21.1 / NeoForge 21.1.268, a 1280×800 native window, and GUI scale 3.

## Observed flow

1. **Initial gates:** the successful fixture had 256 XP, an empty player inventory, no equipped belt, and one Bronze Ingot in a chest. Of 22 materials offers, only Emerald was unlocked and visible in the generated book. All 21 first-acquisition gates were closed.
2. **Chat purchase:** native Page Up and mouse input selected the real **Metals & Gems** navigation link. Clicking Emerald’s **Buy** link delivered one emerald and reduced spendable XP from **256 to 192**, exactly 64 XP. The other materials remained locked.
3. **First possession:** native Shift-click moved the chest’s Bronze Ingot into the player’s inventory. Only Bronze Ingot unlocked. XP remained 192.
4. **Persistent, separate gate:** native Shift-click returned that ingot to the chest. The player again held no bronze, but Bronze Ingot remained discovered, stocked, and visible in the book. Bronze Sheet and the other gated materials stayed locked.
5. **Quest-book purchase:** a native click opened the generated Bronze Ingot card. A native click on **Buy 1 × Bronze Ingot · 8 XP** delivered one new ingot and reduced XP from **192 to 184**. The original QA ingot remained in the chest. The book used the same server purchase route as chat.
6. **Model preview:** after the purchase checks, an explicitly labeled fixture supplied one of every material. The generated shelf displayed all 22 offers after a single native pan. The five new sheet models rendered with their material colors and no missing-texture placeholders. This last frame is a supplied model preview, not purchase or Survival-acquisition evidence.

## Screenshots

- [Chat materials shelf before purchase](native-screens/materials-locked-chat.png): Emerald is available for 64 XP; the exact-material gates are closed.
- [Generated Bronze Ingot card after purchase](native-screens/materials-bronze-bought.png): the real Buy link and 8 XP price; the raw receipt records the delivered item and 184 XP balance.
- [Full materials shelf](native-screens/materials-full-shelf.png): all 22 icons, including the five tinted sheet models, using the labeled preview fixture.

## Fixtures, input, and receipts

`MaterialsShopPlayReview` and `MaterialsShopReviewCapture` exist only under `demo/src/testmod`. They require the explicit `copperline.omniReview=true` property and the owning player of the exact local integrated **Omni Tool Review** world. Setup resets only the materials discovery/stock facts and their matching QA quest cards, clears QA inventory/equipped belts, supplies XP, and places the bronze chest. The helpers open actual views and collect state; they never dispatch a Buy command or synthesize a click.

Native XTest mouse and keyboard actions drove both paid purchases, the chat navigation link, chest acquisition/return, the book card, and map panning. [native-inputs.json](native-inputs.json) preserves the unmodified acknowledgements in one compact bundle. Sixteen relevant raw server/UI snapshots are retained in `native-receipts/`; there are no full-menu slot dumps. The `materials-emerald-bought`, `materials-bronze-acquired`, `materials-bronze-returned`, and `materials-bronze-bought` server receipts establish the arithmetic and independent gates. FTB widget positions are its internal map coordinates; the framebuffer screenshots and native-input coordinates establish the actual book click locations.

The QA client initially had older generated book files. The two runtime copies were backed up and replaced with exact current `supply_shelf.snbt` and `lang/en_us.snbt` output before launch. Their source hashes are in the review receipt. Source authoring files and existing player saves outside the disposable world were untouched.

## Fixture correction and limits

The first attempt exposed a **test-helper transport mistake**: sending `SyncTeamDataMessage` through NeoForge’s `PacketDistributor` bypassed FTB’s Architectury wrapper and disconnected the QA client with a `ClassCastException`. The helper was corrected to `NetworkManager.sendToPlayer`, the exact API used by the pinned FTB `RequestTeamDataMessage`, and the client was restarted before any purchase evidence. The unsupported cosmetic chest-name call had also been removed during the initial helper compile. Neither correction changed production code. [native-log-excerpt.txt](native-log-excerpt.txt) distinguishes the initial fixture failure from the successful run; full local log paths and hashes are retained in the review receipt.

This bounded review covers two single-item purchases, first possession and persistence after removal, separate ingot/sheet gates, the generated chapter, and model rendering. It does not claim a native bulk-purchase, full-inventory, multiplayer, death, or reconnect matrix. Server and authoring test coverage are recorded separately in the root evidence summary.
